package app.melodie

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackStateTest {
    @Test
    fun `timer gain only drops during the fade`() {
        assertEquals(1f, PlaybackState().timerGain)
        assertEquals(1f, PlaybackState(timerMinutes = 15, timerRemainingMs = 30_000).timerGain)
        assertEquals(0.5f, PlaybackState(timerMinutes = 15, timerRemainingMs = 15_000).timerGain)
        assertEquals(0f, PlaybackState(timerMinutes = 15, timerRemainingMs = 0).timerGain)

        val slow = PlaybackState(timerMinutes = 15, timerRemainingMs = 150_000, timerFadeMs = 300_000)
        assertEquals(0.5f, slow.timerGain)
    }
}
