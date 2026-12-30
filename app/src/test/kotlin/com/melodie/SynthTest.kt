package com.melodie

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class SynthTest {
    private fun Synth.renderSeconds(seconds: Double, chunk: Int = 1024): FloatArray {
        val frames = (seconds * SAMPLE_RATE).toInt() / chunk * chunk
        val out = FloatArray(frames * 2)
        val buffer = ShortArray(chunk * 2)
        for (start in out.indices step buffer.size) {
            render(buffer)
            for (i in buffer.indices) out[start + i] = buffer[i] / 32767f
        }
        return out
    }

    private fun FloatArray.channel(index: Int) = FloatArray(size / 2) { this[it * 2 + index] }

    private fun FloatArray.maxStep() = (1 until size).maxOf { abs(this[it] - this[it - 1]) }

    private fun FloatArray.amplitudeAt(hz: Double): Double {
        var re = 0.0
        var im = 0.0
        for (i in indices) {
            val angle = 2 * PI * hz * i / SAMPLE_RATE
            re += this[i] * cos(angle)
            im += this[i] * sin(angle)
        }
        return 2 * hypot(re, im) / size
    }

    @Test
    fun `left plays the carrier and right plays carrier plus beat`() {
        val synth = Synth().apply { carrierHz = 200f; beatHz = 10f; toneVolume = 1f; playing = true }
        synth.renderSeconds(0.5)
        val audio = synth.renderSeconds(4.0)
        val left = audio.channel(0)
        val right = audio.channel(1)
        assertEquals(0.4, left.amplitudeAt(200.0), 0.01)
        assertEquals(0.0, left.amplitudeAt(210.0), 0.01)
        assertEquals(0.4, right.amplitudeAt(210.0), 0.01)
        assertEquals(0.0, right.amplitudeAt(200.0), 0.01)
    }

    @Test
    fun `speaker mode pulses the carrier equally in both channels`() {
        val synth = Synth().apply {
            carrierHz = 200f
            beatHz = 10f
            toneVolume = 1f
            pulsing = true
            playing = true
        }
        synth.renderSeconds(0.5)
        val audio = synth.renderSeconds(4.0)
        val left = audio.channel(0)
        val right = audio.channel(1)
        assertTrue(left.indices.all { abs(left[it] - right[it]) < 0.001f })
        // A full raised cosine pulse leaves half of the carrier and a quarter in each sideband.
        assertEquals(0.2, left.amplitudeAt(200.0), 0.01)
        assertEquals(0.1, left.amplitudeAt(190.0), 0.01)
        assertEquals(0.1, left.amplitudeAt(210.0), 0.01)
    }

    @Test
    fun `switching between headphones and speaker does not click`() {
        val synth = Synth().apply { carrierHz = 500f; beatHz = 40f; toneVolume = 1f; playing = true }
        synth.renderSeconds(0.5)
        val limit = 0.4 * 2 * PI * 540 / SAMPLE_RATE * 1.05 + 0.003
        repeat(100) {
            synth.pulsing = !synth.pulsing
            val audio = synth.renderSeconds(0.03)
            assertTrue(audio.channel(0).maxStep() < limit)
            assertTrue(audio.channel(1).maxStep() < limit)
        }
    }

    @Test
    fun `frequency and volume changes do not click`() {
        val synth = Synth().apply { carrierHz = 500f; beatHz = 40f; toneVolume = 1f; playing = true }
        synth.renderSeconds(0.5)
        // The steepest slope of a clean tone at the highest frequency, plus a little for gain changes.
        val limit = 0.4 * 2 * PI * 540 / SAMPLE_RATE * 1.05 + 0.001
        repeat(100) {
            synth.carrierHz = if (it % 2 == 0) 100f else 500f
            synth.beatHz = if (it % 3 == 0) 0.5f else 40f
            synth.toneVolume = if (it % 5 == 0) 0.2f else 1f
            val audio = synth.renderSeconds(0.03)
            assertTrue(audio.channel(0).maxStep() < limit)
            assertTrue(audio.channel(1).maxStep() < limit)
        }
    }

    @Test
    fun `fades last 50 ms and end in silence`() {
        val synth = Synth().apply { noiseType = NoiseType.PINK; noiseVolume = 1f; toneVolume = 1f; playing = true }
        assertEquals(0f, synth.renderSeconds(0.03)[0], 0.001f)
        synth.renderSeconds(0.5)

        synth.playing = false
        assertTrue(!synth.isSilent)
        val tail = synth.renderSeconds(0.1, chunk = 21)
        assertTrue(synth.isSilent)
        val fadeFrames = SAMPLE_RATE * FADE_MS / 1000
        assertTrue(tail.take(fadeFrames).any { abs(it) > 0.05f })
        assertTrue(tail.drop((fadeFrames + 2) * 2).all { it == 0f })
    }

    @Test
    fun `noise has the right spectrum and a sane level`() {
        for ((type, dbPerOctave) in listOf(NoiseType.WHITE to 0.0, NoiseType.PINK to -3.0, NoiseType.BROWN to -6.0)) {
            val synth = Synth().apply { noiseType = type; noiseVolume = 1f; playing = true }
            synth.renderSeconds(1.0)
            val audio = synth.renderSeconds(8.0).channel(0)

            // Density around 500 Hz and around 4 kHz, averaged over many bins: three octaves apart.
            fun densityDb(center: Int): Double {
                val power = (0 until 150).sumOf { audio.amplitudeAt(center + it * 1.7 - 127).let { a -> a * a } }
                return 10 * log10(power)
            }
            assertEquals("$type slope", dbPerOctave, (densityDb(4000) - densityDb(500)) / 3, 0.7)

            val rms = sqrt(audio.sumOf { (it * it).toDouble() } / audio.size)
            println("$type rms=%.3f peak=%.3f mean=%.4f".format(rms, audio.maxOf { abs(it) }, audio.average()))
            assertTrue("$type rms $rms", rms in 0.05..0.3)
            assertTrue("$type DC offset", abs(audio.average()) < 0.02)
        }
    }

    @Test
    fun `warmth softens the highs and keeps the lows`() {
        fun density(warmth: Float, center: Int): Double {
            val synth = Synth().apply {
                noiseType = NoiseType.WHITE
                noiseVolume = 1f
                noiseWarmth = warmth
                playing = true
            }
            synth.renderSeconds(1.0)
            val audio = synth.renderSeconds(4.0).channel(0)
            return 10 * log10((0 until 60).sumOf { n -> audio.amplitudeAt(center + n * 1.7).let { it * it } })
        }
        assertEquals("lows", 0.0, density(1f, 100) - density(0f, 100), 2.0)
        assertTrue("highs", density(1f, 8000) - density(0f, 8000) < -15)
    }

    private fun frequencySynth(tone: FrequencyTone) =
        Synth().apply { frequencyTone = tone.copy(enabled = true, volume = 1f); playing = true }

    @Test
    fun `waveforms have the right pitch and level`() {
        val expected = mapOf(
            Waveform.SINE to 0.4,
            Waveform.SQUARE to 0.2 * 4 / PI,
            Waveform.TRIANGLE to 0.4 * 8 / (PI * PI),
            Waveform.SAWTOOTH to 0.2 * 2 / PI,
        )
        for ((waveform, amplitude) in expected) {
            val synth = frequencySynth(FrequencyTone(hz = 440f, waveform = waveform))
            synth.renderSeconds(0.5)
            val audio = synth.renderSeconds(2.0)
            assertEquals("$waveform", amplitude, audio.channel(0).amplitudeAt(440.0), 0.01)
            assertTrue("$waveform", audio.channel(0).contentEquals(audio.channel(1)))
        }
    }

    @Test
    fun `sharp waveforms have no false tones and high tones are softer`() {
        for (waveform in listOf(Waveform.SQUARE, Waveform.SAWTOOTH)) {
            val synth = frequencySynth(FrequencyTone(hz = 3000f, waveform = waveform))
            synth.renderSeconds(0.5)
            val audio = synth.renderSeconds(2.0).channel(0)
            assertTrue("$waveform", audio.amplitudeAt(2100.0) < 0.001)
        }
        val high = frequencySynth(FrequencyTone(hz = 16_000f))
        high.renderSeconds(0.5)
        assertEquals(0.1, high.renderSeconds(1.0).channel(0).amplitudeAt(16_000.0), 0.005)
    }

    @Test
    fun `sweep reaches the end frequency and returns`() {
        fun FloatArray.pitch() =
            (1 until size).count { this[it - 1] < 0 && this[it] >= 0 } * SAMPLE_RATE / size.toDouble()

        val synth = frequencySynth(FrequencyTone(hz = 200f, sweep = true, sweepEndHz = 800f, sweepSeconds = 2f))
        val audio = synth.renderSeconds(4.0).channel(0)
        fun pitchAt(seconds: Double) =
            (seconds * SAMPLE_RATE).toInt().let { audio.copyOfRange(it - 2205, it + 2205).pitch() }
        assertEquals(400.0, pitchAt(1.0), 25.0)
        assertEquals(780.0, pitchAt(2.0), 30.0)
        assertEquals(400.0, pitchAt(3.0), 25.0)
    }

    @Test
    fun `full mix rarely reaches full scale and never wraps around`() {
        val synth = Synth().apply { toneVolume = 1f; noiseVolume = 1f; playing = true }
        for (type in listOf(NoiseType.WHITE, NoiseType.PINK, NoiseType.BROWN)) {
            synth.noiseType = type
            val audio = synth.renderSeconds(20.0).channel(0)
            val clipped = audio.count { abs(it) >= 0.9999f }
            println("$type + tone clipped $clipped of ${audio.size}")
            assertTrue(clipped < audio.size / 1000)
            assertTrue(audio.maxStep() < 1f)
        }
    }

    @Test
    fun `master gain of zero is silent`() {
        val synth = Synth().apply { toneVolume = 1f; masterGain = 0f; playing = true }
        synth.renderSeconds(0.5)
        assertTrue(synth.renderSeconds(0.1).all { it == 0f })
    }
}
