package com.spotioffline.feature.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsStateTest {

    @Test
    fun `timestamped lyrics are synced and in time order`() {
        val state = LyricsState.of("[00:01.00]Mot\n[00:05.50]Hai\n[00:10.00]Ba")
        assertTrue(state is LyricsState.Synced)
        val lines = (state as LyricsState.Synced).lines
        assertEquals(listOf("Mot", "Hai", "Ba"), lines.map { it.text.trim() })
        assertEquals(listOf(1000L, 5500L, 10000L), lines.map { it.time })
    }

    @Test
    fun `untimed lyrics are plain`() {
        val state = LyricsState.of("Dong mot\nDong hai")
        assertTrue(state is LyricsState.Plain)
    }

    @Test
    fun `blank lyrics are none`() {
        assertEquals(LyricsState.None, LyricsState.of("   \n  "))
    }
}
