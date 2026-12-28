package app.melodie

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsJsonTest {
    private val mix = Mix(
        carrierHz = 240f,
        beatHz = 2.5f,
        toneVolume = 0.6f,
        noiseType = NoiseType.BROWN,
        noiseVolume = 0.35f,
        ambient = mapOf("rain" to AmbientLevel(true, 0.7f), "waves" to AmbientLevel(false, 0.2f)),
    )

    @Test
    fun `round trip keeps everything`() {
        val settings = AppSettings(mix, listOf(SavedMix("Night \"1\"", mix), SavedMix("Default", Mix())))
        assertEquals(settings, SettingsJson.decode(SettingsJson.encode(settings)))
    }

    @Test
    fun `hand edited values are clamped and unknown sounds skipped`() {
        val decoded = SettingsJson.decode(
            """{"app":"melodie","version":1,"current":{"carrierHz":9999,"beatHz":-3,"toneVolume":"loud",
               "noiseType":"purple","ambient":{"rain":{"enabled":true,"volume":7},"volcano":{"enabled":true}}}}""",
        )
        assertEquals(
            Mix(carrierHz = 500f, beatHz = 0.5f, ambient = mapOf("rain" to AmbientLevel(true, 1f))),
            decoded.mix,
        )
    }

    @Test
    fun `foreign files are rejected`() {
        for (text in listOf("", "hello", "{}", "[]", """{"app":"other","version":1}""", """{"app":"melodie","version":2,"current":{}}""")) {
            assertThrows(text, JSONException::class.java) { SettingsJson.decode(text) }
        }
    }
}
