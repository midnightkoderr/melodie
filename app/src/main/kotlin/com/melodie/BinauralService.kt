package com.melodie

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.media.session.PlaybackState as SessionState

/** [timerMinutes] is 0 when the timer is off. The timer only runs down while sound is playing. */
data class PlaybackState(
    val isPlaying: Boolean = false,
    val isActive: Boolean = false,
    val timerMinutes: Int = 0,
    val timerRemainingMs: Long = 0,
    val timerFadeMs: Long = 30_000,
) {
    /** 1 until the fade at the end of the sleep timer begins, then falls linearly to 0. */
    val timerGain: Float
        get() = if (timerMinutes == 0) 1f else (timerRemainingMs.toFloat() / timerFadeMs).coerceIn(0f, 1f)
}

/** How the UI talks to [BinauralService] and sees what it is doing. Main thread only. */
class PlaybackController(private val context: Context) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun play() {
        ContextCompat.startForegroundService(context, BinauralService.intent(context, BinauralService.ACTION_PLAY))
    }

    fun pause() = sendIfActive(BinauralService.ACTION_PAUSE)

    fun stop() = sendIfActive(BinauralService.ACTION_STOP)

    fun setTimer(minutes: Int) =
        updateState { it.copy(timerMinutes = minutes, timerRemainingMs = minutes * 60_000L) }

    internal fun updateState(transform: (PlaybackState) -> PlaybackState) = _state.update(transform)

    private fun sendIfActive(action: String) {
        if (state.value.isActive) context.startService(BinauralService.intent(context, action))
    }
}

/** Owns every sound source, so that they always start, fade and stop together. */
class BinauralService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as MelodieApp
    private val controller get() = app.playback
    private val isPlaying get() = controller.state.value.isPlaying

    private val engine = AudioEngine()
    private lateinit var mixer: AmbientMixer
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var focusRequest: AudioFocusRequest
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var session: MediaSession

    private var mix: Mix? = null
    private var hasFocus = false
    private var resumeAfterInterruption = false
    private var playAlongside = false
    private var stopJob: Job? = null
    private var callJob: Job? = null
    private var timerJob: Job? = null
    private var noisyReceiverRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    override fun onCreate() {
        super.onCreate()
        mixer = AmbientMixer(this, scope)
        audioManager = getSystemService(AudioManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        // The mixer coroutine and the sleep timer must keep running with the screen off.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "melodie:playback")
            .apply { setReferenceCounted(false) }
        // Ducking is left to the system, which lowers all of the app's audio together.
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(::onFocusChange)
            .build()
        session = createSession()

        scope.launch {
            app.repository.settings.filterNotNull().map { it.mix }.distinctUntilChanged().collect {
                mix = it
                applyMix(it)
                // Switching the last sound off should not leave the app "playing" silence.
                if (it.isEverythingOff) pause()
            }
        }
        scope.launch {
            app.repository.settings.filterNotNull().map { it.playAlongside }.distinctUntilChanged().collect {
                playAlongside = it
                if (it) abandonFocus()
                if (isPlaying) play() // Takes focus or starts watching for calls, whichever now applies.
            }
        }
        scope.launch {
            app.repository.settings.filterNotNull().map { it.timerFadeSeconds }.distinctUntilChanged().collect { seconds ->
                controller.updateState { it.copy(timerFadeMs = seconds * 1000L) }
            }
        }
        scope.launch {
            controller.state.map { it.timerGain }.distinctUntilChanged().collect {
                engine.synth.masterGain = it
                mixer.masterGain = it
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Required after every startForegroundService(), whatever the action turns out to be.
        startInForeground()
        when (intent?.action) {
            ACTION_PLAY -> play()
            ACTION_PAUSE -> pause()
            else -> stop()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isPlaying) stop()
    }

    override fun onDestroy() {
        haltAudio()
        abandonFocus()
        controller.updateState { it.copy(isActive = false) }
        mixer.release()
        session.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun play() {
        stopJob?.cancel()
        stopJob = null
        resumeAfterInterruption = false
        if (!playAlongside && !hasFocus) {
            hasFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        val allowed = if (playAlongside) !isInCall() else hasFocus
        if (!allowed) { // For example during a phone call.
            if (!isPlaying) stop()
            return
        }
        controller.updateState { it.copy(isPlaying = true, isActive = true) }
        mix?.let(::applyMix)
        mixer.setPlaying(true)
        wakeLock.acquire()
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            noisyReceiverRegistered = true
        }
        startTimer()
        watchCalls()
        publishState()
    }

    /** Keeps the notification, so that playback can be resumed from the lock screen. */
    private fun pause() {
        resumeAfterInterruption = false
        if (!isPlaying) return
        haltAudio()
        publishState()
    }

    private fun stop() {
        resumeAfterInterruption = false
        haltAudio()
        abandonFocus()
        controller.updateState { it.copy(isActive = false) }
        stopJob?.cancel()
        stopJob = scope.launch {
            delay(FADE_OUT_WAIT_MS)
            ServiceCompat.stopForeground(this@BinauralService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun haltAudio() {
        engine.stop()
        mixer.setPlaying(false)
        timerJob?.cancel()
        timerJob = null
        if (noisyReceiverRegistered) {
            unregisterReceiver(noisyReceiver)
            noisyReceiverRegistered = false
        }
        if (wakeLock.isHeld) wakeLock.release()
        controller.updateState { it.copy(isPlaying = false) }
    }

    private fun applyMix(mix: Mix) {
        engine.synth.apply {
            carrierHz = mix.carrierHz
            beatHz = mix.beatHz
            toneVolume = if (mix.toneEnabled) mix.toneVolume else 0f
            pulsing = mix.toneMode == ToneMode.SPEAKER
            noiseType = mix.noiseType
            noiseVolume = mix.noiseVolume
            noiseWarmth = mix.noiseWarmth
            frequencyTone = mix.frequency
        }
        // With only ambient sounds on there is no reason to keep streaming silence.
        if (isPlaying && mix.hasSynth) engine.start() else engine.stop()
        mixer.setVolumes(mix.audibleAmbient)
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (true) {
                val fading = controller.state.value.timerGain < 1f
                delay(if (fading) 100 else 250)
                val now = SystemClock.elapsedRealtime()
                val elapsed = now - last
                last = now
                if (controller.state.value.timerMinutes == 0) continue
                controller.updateState {
                    it.copy(timerRemainingMs = (it.timerRemainingMs - elapsed).coerceAtLeast(0))
                }
                if (controller.state.value.timerRemainingMs == 0L) {
                    onTimerFinished()
                    return@launch
                }
            }
        }
    }

    private fun onTimerFinished() {
        // Leave the gain at zero until the fade out is over; resetting the timer would raise it again.
        stop()
        scope.launch {
            delay(FADE_OUT_WAIT_MS / 2)
            controller.setTimer(0)
        }
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (resumeAfterInterruption) play()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseForInterruption()
            AudioManager.AUDIOFOCUS_LOSS -> {
                pause()
                abandonFocus()
            }
        }
    }

    private fun pauseForInterruption() {
        val wasPlaying = isPlaying || resumeAfterInterruption
        pause()
        resumeAfterInterruption = wasPlaying
    }

    private fun isInCall() = audioManager.mode != AudioManager.MODE_NORMAL

    /**
     * Playing alongside other apps means not holding audio focus, and so not hearing about calls either.
     * The audio mode covers ringing, phone calls and internet calls, and reading it needs no permission.
     */
    private fun watchCalls() {
        callJob?.cancel()
        callJob = null
        if (!playAlongside) return
        callJob = scope.launch {
            while (isPlaying || resumeAfterInterruption) {
                delay(CALL_CHECK_MS)
                if (isInCall()) {
                    if (isPlaying) pauseForInterruption()
                } else if (resumeAfterInterruption) {
                    play() // Starts a new watcher.
                    return@launch
                }
            }
        }
    }

    private fun abandonFocus() {
        audioManager.abandonAudioFocusRequest(focusRequest)
        hasFocus = false
    }

    private fun createSession() = MediaSession(this, "Melodie").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onStop() = this@BinauralService.stop()
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == ACTION_STOP) this@BinauralService.stop()
            }
        })
        setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Melodie")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, NOTIFICATION_TEXT)
                .build(),
        )
        isActive = true
    }

    private fun publishState() {
        updateSession()
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun startInForeground() {
        updateSession()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    private fun updateSession() {
        session.setPlaybackState(
            SessionState.Builder()
                .setActions(
                    SessionState.ACTION_PLAY or SessionState.ACTION_PAUSE or
                        SessionState.ACTION_PLAY_PAUSE or SessionState.ACTION_STOP,
                )
                // Android 13+ builds the media controls from the session, not from the notification.
                .addCustomAction(
                    SessionState.CustomAction.Builder(ACTION_STOP, "Stop", R.drawable.ic_stop).build(),
                )
                .setState(
                    if (isPlaying) SessionState.STATE_PLAYING else SessionState.STATE_PAUSED,
                    SessionState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build(),
        )
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val playPause = if (isPlaying) {
            action(R.drawable.ic_pause, "Pause", ACTION_PAUSE)
        } else {
            action(R.drawable.ic_play_arrow, "Play", ACTION_PLAY)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_graphic_eq)
            .setContentTitle("Melodie")
            .setContentText(NOTIFICATION_TEXT)
            .setContentIntent(openApp)
            .setOngoing(isPlaying)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(playPause)
            .addAction(action(R.drawable.ic_stop, "Stop", ACTION_STOP))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1),
            )
            .build()
    }

    private fun action(icon: Int, title: String, action: String): Notification.Action {
        val pendingIntent = PendingIntent.getForegroundService(
            this, 0, intent(this, action), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(Icon.createWithResource(this, icon), title, pendingIntent).build()
    }

    companion object {
        const val ACTION_PLAY = "app.melodie.PLAY"
        const val ACTION_PAUSE = "app.melodie.PAUSE"
        const val ACTION_STOP = "app.melodie.STOP"

        private const val CHANNEL_ID = "playback"
        private const val NOTIFICATION_ID = 1
        private const val NOTIFICATION_TEXT = "Binaural beats and ambient sounds"

        /** The 50 ms fade plus the time the audio buffers need to drain. */
        private const val FADE_OUT_WAIT_MS = 300L
        private const val CALL_CHECK_MS = 1_000L

        fun intent(context: Context, action: String): Intent =
            Intent(context, BinauralService::class.java).setAction(action)
    }
}
