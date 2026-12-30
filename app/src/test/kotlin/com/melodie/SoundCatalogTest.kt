package com.melodie

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundCatalogTest {
    /** Settings and backups store the id, so it must keep matching the file. */
    @Test
    fun `every id is the name of its file`() {
        for (sound in SoundCatalog.sounds) {
            assertEquals(sound.id, R.raw::class.java.getField(sound.id).getInt(null), sound.resId)
        }
        assertEquals(SoundCatalog.sounds.size, SoundCatalog.byId.size)
    }

    @Test
    fun `every sound has complete credits`() {
        for (sound in SoundCatalog.sounds) {
            assertTrue(sound.id, sound.title.isNotBlank() && sound.author.isNotBlank())
            assertTrue(sound.id, sound.sourceUrl.startsWith("https://"))
        }
    }
}
