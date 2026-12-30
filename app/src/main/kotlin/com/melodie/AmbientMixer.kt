package app.melodie

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ogg.OggExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Plays any number of looping ambient sounds. Main thread only.
 *
 * Only sounds with a volume above zero hold a player. One coroutine drives every fade and loop, and
 * sleeps for up to a second at a time while nothing is changing.
 */
class AmbientMixer(private val context: Context, scope: CoroutineScope) {
    private val tracks = LinkedHashMap<String, LoopingTrack>()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    private var playing = false
    private var fade = 0f
    private var lastStep = 0L

    /** Sleep timer fade, 0..1. */
    var masterGain = 1f
        set(value) {
            if (field != value) {
                field = value
                wake.trySend(Unit)
            }
        }

    private val job = scope.launch {
        while (true) {
            val pause = step()
            if (pause == null) wake.receive() else withTimeoutOrNull(pause) { wake.receive() }
        }
    }

    /** Sets which sounds are heard, as sound id to slider volume. Everything else fades out. */
    fun setVolumes(volumes: Map<String, Float>) {
        for ((id, track) in tracks) {
            if (id !in volumes) track.targetGain = 0f
        }
        for ((id, volume) in volumes) {
            val sound = SoundCatalog.byId[id] ?: continue
            if (volume <= 0f) {
                tracks[id]?.targetGain = 0f
            } else {
                tracks.getOrPut(id) { LoopingTrack(context, sound.resId) }.targetGain = sliderToGain(volume)
            }
        }
        wake.trySend(Unit)
    }

    fun setPlaying(value: Boolean) {
        playing = value
        wake.trySend(Unit)
    }

    fun release() {
        job.cancel()
        tracks.values.forEach { it.release() }
        tracks.clear()
    }

    /** Advances every ramp. Returns the time until the next step, or null to wait for a change. */
    private fun step(): Long? {
        val now = SystemClock.uptimeMillis()
        // Capped, so that the first step after an idle period starts a ramp instead of finishing it.
        val rampStep = (now - lastStep).coerceIn(1, 2 * RAMP_STEP_MS).toFloat() / FADE_MS
        lastStep = now

        fade = moveTowards(fade, if (playing) 1f else 0f, rampStep)
        val audible = fade > 0f

        val iterator = tracks.values.iterator()
        while (iterator.hasNext()) {
            val track = iterator.next()
            track.gain = if (audible) moveTowards(track.gain, track.targetGain, rampStep) else track.targetGain
            if (track.gain == 0f && track.targetGain == 0f) {
                track.release()
                iterator.remove()
            }
        }

        var next = Long.MAX_VALUE
        for (track in tracks.values) {
            next = minOf(next, track.update(audible, fade * masterGain))
        }
        val ramping = fade != (if (playing) 1f else 0f) || tracks.values.any { it.gain != it.targetGain }
        return when {
            ramping -> RAMP_STEP_MS
            !audible || tracks.isEmpty() -> null
            else -> next
        }
    }

    private companion object {
        const val RAMP_STEP_MS = 10L
    }
}

/**
 * One endlessly looping sound.
 *
 * Player.REPEAT_MODE_ONE is not gapless for Ogg Opus: Media3 trims neither the encoder delay nor the
 * padding of these files, which leaves a gap of up to about 25 ms at every loop. So two players take
 * turns, and the next one fades in over the last moments of the current one. The second player has
 * no decoder or buffers except around the loop point.
 */
@OptIn(UnstableApi::class)
private class LoopingTrack(context: Context, resId: Int) {
    var targetGain = 0f
    var gain = 0f

    private var current = createPlayer(context, resId).apply { prepare() }
    private var standby = createPlayer(context, resId)
    private var overlapping = false

    /** Applies [master] and handles looping. Returns the milliseconds until it needs to run again. */
    fun update(active: Boolean, master: Float): Long {
        current.playWhenReady = active
        standby.playWhenReady = active && overlapping
        val volume = gain * master
        if (!active) return Long.MAX_VALUE

        if (current.playerError != null) return ERROR_POLL_MS // Unplayable file: stay silent.

        val ended = current.playbackState == Player.STATE_ENDED
        val duration = current.duration
        if (!ended && duration == C.TIME_UNSET) {
            current.volume = volume
            return NOT_READY_POLL_MS
        }
        val remaining = if (ended) 0L else (duration - current.currentPosition).coerceAtLeast(0L)

        if (remaining <= PREPARE_AHEAD_MS && standby.playbackState == Player.STATE_IDLE) {
            standby.prepare()
        }
        if (remaining > OVERLAP_MS) {
            current.volume = volume
            val event = if (remaining > PREPARE_AHEAD_MS) PREPARE_AHEAD_MS else OVERLAP_MS
            return (remaining - event).coerceIn(OVERLAP_STEP_MS, MAX_POLL_MS)
        }

        overlapping = true
        standby.playWhenReady = true
        if (remaining > 0) {
            // Equal power, because the two ends of the loop are uncorrelated.
            val angle = (1.0 - remaining.toDouble() / OVERLAP_MS) * PI / 2
            current.volume = volume * cos(angle).toFloat()
            standby.volume = volume * sin(angle).toFloat()
            return OVERLAP_STEP_MS
        }

        val finished = current
        current = standby
        standby = finished
        overlapping = false
        current.volume = volume
        standby.playWhenReady = false
        standby.stop() // Frees the decoder.
        standby.seekTo(0)
        return OVERLAP_STEP_MS
    }

    fun release() {
        current.release()
        standby.release()
    }

    private fun createPlayer(context: Context, resId: Int): ExoPlayer {
        // Audio only, raw resources only, Ogg only: no video, network or other container code.
        val renderers = RenderersFactory { handler, _, audioListener, _, _ ->
            arrayOf(MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audioListener))
        }
        val sources = ProgressiveMediaSource.Factory(
            { RawResourceDataSource(context) },
            ExtractorsFactory { arrayOf(OggExtractor()) },
        )
        val uri = Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .path(resId.toString())
            .build()
        return ExoPlayer.Builder(context, renderers, sources).build().apply {
            // The service handles audio focus for all sound sources together.
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ false,
            )
            volume = 0f
            setMediaItem(MediaItem.fromUri(uri))
        }
    }

    private companion object {
        const val OVERLAP_MS = 400L
        const val OVERLAP_STEP_MS = 15L
        const val PREPARE_AHEAD_MS = 3_000L
        const val NOT_READY_POLL_MS = 50L
        const val MAX_POLL_MS = 1_000L
        const val ERROR_POLL_MS = 5_000L
    }
}
