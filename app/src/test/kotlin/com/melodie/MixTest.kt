package com.melodie

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixTest {
    private val on = AmbientLevel(true, 0.7f)

    private fun Mix.kindsOn() =
        listOf(toneEnabled, noiseType != NoiseType.OFF, frequency.enabled, ambient.values.any { it.enabled }).count { it }

    @Test
    fun `switching one kind on switches the others off`() {
        val ambient = Mix().withAmbient("rain", on)
        assertEquals(1, ambient.kindsOn())
        assertFalse(ambient.hasSynth)

        val noise = ambient.withNoise(NoiseType.WHITE)
        assertEquals(1, noise.kindsOn())
        assertTrue(noise.audibleAmbient.isEmpty())

        val frequency = noise.withFrequency(noise.frequency.copy(enabled = true))
        assertEquals(1, frequency.kindsOn())
        assertTrue(frequency.hasSynth)

        val tone = frequency.withTone(true)
        assertEquals(1, tone.kindsOn())
        assertTrue(tone.toneEnabled)
    }

    @Test
    fun `ambient sounds layer and keep their volume while off`() {
        val layered = Mix().withAmbient("rain", on).withAmbient("wind", on)
        assertEquals(setOf("rain", "wind"), layered.audibleAmbient.keys)
        assertEquals(0.7f, layered.withTone(true).ambient.getValue("rain").volume)
    }

    @Test
    fun `switching a kind off leaves everything off`() {
        assertFalse(Mix().isEverythingOff)
        assertTrue(Mix().withTone(false).isEverythingOff)
        assertEquals(0, Mix().withTone(false).kindsOn())
        assertEquals(0, Mix().withNoise(NoiseType.PINK).withNoise(NoiseType.OFF).kindsOn())
        assertEquals(0, Mix().withAmbient("rain", on).withAmbient("rain", on.copy(enabled = false)).kindsOn())
    }

    @Test
    fun `files with several kinds on are repaired`() {
        val layered = Mix(toneEnabled = true, noiseType = NoiseType.BROWN, ambient = mapOf("rain" to on))
        val repaired = SettingsJson.decode(SettingsJson.encode(AppSettings(layered))).mix
        assertEquals(1, repaired.kindsOn())
        assertEquals(setOf("rain"), repaired.audibleAmbient.keys)
    }
}
