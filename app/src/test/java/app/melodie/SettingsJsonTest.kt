package app.melodie

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsJsonTest {
    private val mix = Mix(
        toneEnabled = false,
        carrierHz = 240f,
        beatHz = 2.5f,
        toneVolume = 0.6f,
        toneMode = ToneMode.SPEAKER,
        noiseType = NoiseType.BROWN,
        noiseVolume = 0.35f,
        noiseWarmth = 0.25f,
        ambient = mapOf("rain" to AmbientLevel(false, 0.7f), "waves" to AmbientLevel(false, 0.2f)),
    )

    @Test
    fun `round trip keeps everything`() {
        val rain = mix.withAmbient("rain", AmbientLevel(true, 0.7f))
        val tone = FrequencyTone(true, 1234.5f, 0.2f, Waveform.SAWTOOTH, true, 60f, 30f, true, 7.5f)
        val saved = listOf(SavedMix("Tone", mix.withFrequency(tone)), SavedMix("Night \"1\"", mix), SavedMix("Rain", rain), SavedMix("Default", Mix()))
        val settings = AppSettings(mix, saved, haptics = false, playAlongside = true, timerFadeSeconds = 300)
        assertEquals(settings, SettingsJson.decode(SettingsJson.encode(settings)))
    }

    @Test
    fun `hand edited values are clamped and unknown sounds skipped`() {
        val decoded = SettingsJson.decode(
            """{"app":"melodie","version":1,"timerFadeSeconds":7,"current":{"carrierHz":9999,"beatHz":-3,"toneVolume":"loud",
               "noiseType":"purple","ambient":{"rain":{"enabled":true,"volume":7},"volcano":{"enabled":true}}}}""",
        )
        assertEquals(
            Mix(toneEnabled = false, carrierHz = 500f, beatHz = 0.5f, ambient = mapOf("rain" to AmbientLevel(true, 1f))),
            decoded.mix,
        )
        assertEquals("haptics default to on", true, decoded.haptics)
        assertEquals(30, decoded.timerFadeSeconds)
    }

    @Test
    fun `foreign files are rejected`() {
        for (text in listOf("", "hello", "{}", "[]", """{"app":"other","version":1}""", """{"app":"melodie","version":2,"current":{}}""")) {
            assertThrows(text, JSONException::class.java) { SettingsJson.decode(text) }
        }
    }
}
