package app.melodie

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val SAMPLE_RATE = 44_100
const val FADE_MS = 50

enum class NoiseType { OFF, WHITE, PINK, BROWN }

enum class Waveform { SINE, SQUARE, TRIANGLE, SAWTOOTH }

/** Everything the Frequency tab controls. Immutable, so the audio thread always sees a consistent set. */
data class FrequencyTone(
    val enabled: Boolean = false,
    val hz: Float = 440f,
    val volume: Float = 0.3f,
    val waveform: Waveform = Waveform.SINE,
    val sweep: Boolean = false,
    val sweepEndHz: Float = 880f,
    /** Time from [hz] to [sweepEndHz]. The sweep then returns in the same time. */
    val sweepSeconds: Float = 10f,
    val pulse: Boolean = false,
    val pulseHz: Float = 4f,
)

/** Sliders are linear in the UI; squaring tracks perceived loudness far better. */
fun sliderToGain(volume: Float): Float = volume * volume

/**
 * The DSP, free of Android classes so it can be unit tested.
 *
 * Properties may be set from any thread. [render] must only be called by one thread at a time.
 */
class Synth(private val sampleRate: Int = SAMPLE_RATE) {
    @Volatile var carrierHz = 200f
    @Volatile var beatHz = 6f
    @Volatile var toneVolume = 0f

    /**
     * Off: a different tone in each ear, which needs headphones. On: the carrier in both channels,
     * pulsing at the beat frequency, which works on any speaker.
     */
    @Volatile var pulsing = false
    @Volatile var noiseType = NoiseType.OFF
    @Volatile var noiseVolume = 0f

    /** Softens the highs of the noise: 0 leaves it as it is, 1 is the darkest. */
    @Volatile var noiseWarmth = 0f

    @Volatile var frequencyTone = FrequencyTone()

    /** Sleep timer fade, 0..1. */
    @Volatile var masterGain = 1f

    /** Drives the linear fade in and out. */
    @Volatile var playing = false

    private var leftPhase = 0.0
    private var rightPhase = 0.0
    private var pulsePhase = 0.0

    private val oscillator = Oscillator(sampleRate)

    private val fadeStep = 1000f / (FADE_MS * sampleRate)
    private var fade = 0f

    // Gains glide to their targets over about 20 ms so that slider moves don't produce zipper noise.
    private val glide = 1f - exp(-1f / (0.02f * sampleRate))
    private var toneGain = 0f
    private var pulse = 0f
    private var whiteGain = 0f
    private var pinkGain = 0f
    private var brownGain = 0f
    private var master = 1f

    // One-pole low-pass for the noise. A coefficient of 1 passes everything through unchanged.
    private var warmthCoefficient = 1f
    private var warmNoise = 0f

    private var rng = 0x2545F491
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f
    private var b3 = 0f
    private var b4 = 0f
    private var b5 = 0f
    private var b6 = 0f
    private var brown = 0f

    /** True once the fade out has finished, so nothing audible is left to write. */
    val isSilent: Boolean get() = !playing && fade == 0f

    /** Fills [out] with interleaved 16-bit stereo. */
    fun render(out: ShortArray) {
        val leftStep = TWO_PI * carrierHz / sampleRate
        val rightStep = TWO_PI * (carrierHz + beatHz) / sampleRate
        val pulseStep = TWO_PI * beatHz / sampleRate
        val pulseTarget = if (pulsing) 1f else 0f
        val toneTarget = sliderToGain(toneVolume) * TONE_LEVEL
        val noiseTarget = sliderToGain(noiseVolume)
        val whiteTarget = if (noiseType == NoiseType.WHITE) noiseTarget * WHITE_LEVEL else 0f
        val pinkTarget = if (noiseType == NoiseType.PINK) noiseTarget * PINK_LEVEL else 0f
        val brownTarget = if (noiseType == NoiseType.BROWN) noiseTarget * BROWN_LEVEL else 0f
        val warmthTarget = warmthCoefficientFor(noiseWarmth)
        oscillator.configure(frequencyTone)
        val masterTarget = masterGain
        val fadeTarget = playing

        var i = 0
        while (i + 1 < out.size) {
            toneGain += (toneTarget - toneGain) * glide
            pulse += (pulseTarget - pulse) * glide
            whiteGain += (whiteTarget - whiteGain) * glide
            pinkGain += (pinkTarget - pinkGain) * glide
            brownGain += (brownTarget - brownGain) * glide
            master += (masterTarget - master) * glide
            fade = if (fadeTarget) (fade + fadeStep).coerceAtMost(1f) else (fade - fadeStep).coerceAtLeast(0f)

            var noise = 0f
            if (whiteGain > INAUDIBLE) noise += nextWhite() * whiteGain
            if (pinkGain > INAUDIBLE) noise += nextPink() * pinkGain
            if (brownGain > INAUDIBLE) noise += nextBrown() * brownGain
            warmthCoefficient += (warmthTarget - warmthCoefficient) * glide
            warmNoise += (noise - warmNoise) * warmthCoefficient
            noise = warmNoise

            val gain = fade * master
            var left = sin(leftPhase).toFloat()
            var right = sin(rightPhase).toFloat()
            if (pulse > INAUDIBLE) {
                // The right channel blends into the left one, so that the two never cancel out in mono.
                right += (left - right) * pulse
                val envelope = 1f - pulse * (0.5f + 0.5f * cos(pulsePhase).toFloat())
                left *= envelope
                right *= envelope
            }
            val mono = noise + oscillator.next()
            out[i++] = toPcm((left * toneGain + mono) * gain)
            out[i++] = toPcm((right * toneGain + mono) * gain)

            // The phase carries over between buffers and frequency changes, so the wave never jumps.
            leftPhase = (leftPhase + leftStep) % TWO_PI
            rightPhase = (rightPhase + rightStep) % TWO_PI
            pulsePhase = (pulsePhase + pulseStep) % TWO_PI
        }
    }

    /** The slider moves the cutoff from 16 kHz down to 500 Hz, evenly in octaves. */
    private fun warmthCoefficientFor(warmth: Float): Float {
        if (warmth <= 0f) return 1f
        val cutoff = 16_000.0 * (500.0 / 16_000.0).pow(warmth.toDouble())
        return (1 - exp(-TWO_PI * cutoff / sampleRate)).toFloat()
    }

    private fun toPcm(sample: Float): Short =
        (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

    /** Uniform white noise in -1..1 (xorshift32: no allocation and no locking, unlike Random). */
    private fun nextWhite(): Float {
        rng = rng xor (rng shl 13)
        rng = rng xor (rng ushr 17)
        rng = rng xor (rng shl 5)
        return rng * (1f / 2_147_483_648f)
    }

    /** Paul Kellet's refined filter: -3 dB per octave, within 0.05 dB above 9 Hz at 44.1 kHz. */
    private fun nextPink(): Float {
        val white = nextWhite()
        b0 = 0.99886f * b0 + white * 0.0555179f
        b1 = 0.99332f * b1 + white * 0.0750759f
        b2 = 0.96900f * b2 + white * 0.1538520f
        b3 = 0.86650f * b3 + white * 0.3104856f
        b4 = 0.55000f * b4 + white * 0.5329522f
        b5 = -0.7616f * b5 - white * 0.0168980f
        val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f
        b6 = white * 0.115926f
        return pink * 0.11f
    }

    /** Integrated white noise. The slight leak stops the integrator from drifting off to a DC offset. */
    private fun nextBrown(): Float {
        brown = (brown + 0.02f * nextWhite()) / 1.02f
        return brown * 3.5f
    }

    private companion object {
        const val TWO_PI = 2.0 * PI

        // Headroom: a full-volume tone plus full-volume noise only rarely reaches the clamp.
        const val TONE_LEVEL = 0.4f

        // White is as loud as pink by A-weighted level. Its highs would otherwise make it far louder.
        const val WHITE_LEVEL = 0.22f
        const val PINK_LEVEL = 0.8f
        const val BROWN_LEVEL = 0.8f
        const val INAUDIBLE = 1e-5f
    }
}

/**
 * The tone of the Frequency tab.
 *
 * Square and sawtooth waves drawn point by point contain harmonics above half the sample rate, which
 * come back as false low tones. PolyBLEP and PolyBLAMP round the corners off just enough to avoid that.
 */
private class Oscillator(private val sampleRate: Int) {
    private var tone = FrequencyTone()
    private var waveform = Waveform.SINE

    // All phases run from 0 to 1.
    private var phase = 0.0
    private var sweepPhase = 0.0
    private var pulsePhase = 0.0

    private var step = 0.0
    private var level = 0f
    private var untilUpdate = 0

    private val glide = 1f - exp(-1f / (0.02f * sampleRate))
    private var gain = 0f
    private var pulse = 0f

    fun configure(newTone: FrequencyTone) {
        if (newTone.sweep && !tone.sweep) sweepPhase = 0.0
        tone = newTone
        if (gain < INAUDIBLE) waveform = newTone.waveform
    }

    fun next(): Float {
        if (!tone.enabled && gain < INAUDIBLE) return 0f
        if (untilUpdate-- <= 0) {
            untilUpdate = UPDATE_FRAMES - 1
            updatePitch()
        }
        // A new waveform waits for the old one to fade out, because jumping between shapes would click.
        val changing = waveform != tone.waveform
        if (changing && gain < INAUDIBLE) waveform = tone.waveform
        val target = if (tone.enabled && !changing) level else 0f
        gain += (target - gain) * glide
        pulse += ((if (tone.pulse) 1f else 0f) - pulse) * glide

        val envelope = 1f - pulse * (0.5f + 0.5f * cos(2 * PI * pulsePhase).toFloat())
        val sample = shape(phase, step).toFloat() * gain * envelope
        phase = (phase + step) % 1.0
        pulsePhase = (pulsePhase + tone.pulseHz / sampleRate) % 1.0
        return sample
    }

    private fun updatePitch() {
        var hz = tone.hz.toDouble()
        if (tone.sweep) {
            sweepPhase = (sweepPhase + UPDATE_FRAMES / (2.0 * tone.sweepSeconds * sampleRate)) % 1.0
            val position = 1 - abs(2 * sweepPhase - 1) // 0 to 1 and back
            hz *= (tone.sweepEndHz / hz).pow(position) // Even in octaves, as pitch is heard.
        }
        step = hz / sampleRate
        // High tones can be harmful before they sound loud, so the level falls above 1 kHz.
        val softening = if (hz > 1000) sqrt(1000 / hz) else 1.0
        level = (sliderToGain(tone.volume) * LEVEL * softening).toFloat()
        if (tone.waveform == Waveform.SQUARE || tone.waveform == Waveform.SAWTOOTH) level *= BUZZY_LEVEL
    }

    private fun shape(t: Double, dt: Double): Double {
        val sine = sin(2 * PI * t)
        if (waveform == Waveform.SINE) return sine
        val fundamental = sine * when (waveform) {
            Waveform.SQUARE -> 4 / PI
            Waveform.TRIANGLE -> 8 / (PI * PI)
            else -> -2 / PI
        }
        // Near 7 kHz the harmonics leave the audible range, and what remains of any shape is a sine.
        val blend = ((dt * sampleRate - 5500) / 1850).coerceIn(0.0, 1.0)
        if (blend == 1.0) return fundamental
        val wave = when (waveform) {
            Waveform.SQUARE -> (if (t < 0.5) 1 else -1) + blep(t, dt) - blep((t + 0.5) % 1.0, dt)
            Waveform.TRIANGLE -> {
                val line = if (t < 0.25) 4 * t else if (t < 0.75) 2 - 4 * t else 4 * t - 4
                line + 4 * dt * (blamp((t + 0.25) % 1.0, dt) - blamp((t + 0.75) % 1.0, dt))
            }
            else -> 2 * t - 1 - blep(t, dt)
        }
        return wave + (fundamental - wave) * blend
    }

    /** Smooths a jump at t = 0. */
    private fun blep(t: Double, dt: Double): Double = when {
        t < dt -> (t / dt).let { 2 * it - it * it - 1 }
        t > 1 - dt -> ((t - 1) / dt).let { it * it + 2 * it + 1 }
        else -> 0.0
    }

    /** Smooths a corner at t = 0. */
    private fun blamp(t: Double, dt: Double): Double = when {
        t < dt -> (t / dt - 1).let { -it * it * it / 3 }
        t > 1 - dt -> ((t - 1) / dt + 1).let { it * it * it / 3 }
        else -> 0.0
    }

    private companion object {
        const val UPDATE_FRAMES = 16
        const val LEVEL = 0.4f
        const val BUZZY_LEVEL = 0.5f // Square and sawtooth waves sound much louder than a sine.
        const val INAUDIBLE = 0.0005f
    }
}

/** Streams [synth] to an [AudioTrack] from a dedicated thread, which only exists while there is sound. */
class AudioEngine {
    val synth = Synth()

    private val lock = Any()
    private var thread: Thread? = null

    fun start() = synchronized(lock) {
        synth.playing = true
        if (thread == null) {
            thread = Thread(::writeLoop, "melodie-synth").apply { start() }
        }
    }

    /** Fades out, lets the last buffer drain, then frees the track. Does not block. */
    fun stop() {
        synth.playing = false
    }

    private fun writeLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buffer = ShortArray(CHUNK_FRAMES * 2)
        var track: AudioTrack? = null
        try {
            track = createTrack().apply { play() }
            while (true) {
                // Checked under the lock so that a start() racing with the end of a fade out either
                // keeps this thread alive or sees thread == null and creates a new one.
                val done = synchronized(lock) {
                    synth.isSilent.also { if (it) thread = null }
                }
                if (done) break

                synth.render(buffer)
                val written = track!!.write(buffer, 0, buffer.size)
                if (written < 0) {
                    // Typically ERROR_DEAD_OBJECT after an audio route change or a server restart.
                    Log.w(TAG, "AudioTrack write failed ($written), recreating")
                    track.release()
                    track = createTrack().apply { play() }
                }
            }
            track.stop()
            Thread.sleep(DRAIN_MS)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Audio output failed", e)
            synchronized(lock) { if (thread === Thread.currentThread()) thread = null }
        } finally {
            track?.release()
        }
    }

    private fun createTrack(): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(minBytes, CHUNK_FRAMES * 2 * BYTES_PER_FRAME))
            .build()
    }

    private companion object {
        const val TAG = "AudioEngine"
        const val CHUNK_FRAMES = 1024 // 23 ms
        const val BYTES_PER_FRAME = 4
        const val DRAIN_MS = 150L
    }
}

/** Moves [from] towards [to] by at most [step]. */
fun moveTowards(from: Float, to: Float, step: Float): Float =
    if (abs(to - from) <= step) to else if (to > from) from + step else from - step
