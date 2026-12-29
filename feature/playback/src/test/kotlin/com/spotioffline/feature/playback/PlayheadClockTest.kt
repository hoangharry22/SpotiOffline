package com.spotioffline.feature.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayheadClockTest {
    /** A player whose reported position is refreshed only every [everyMs], starting at [offsetMs] into the cycle. */
    private fun reported(nowMs: Long, startPositionMs: Long, everyMs: Long, offsetMs: Long): Long {
        val refreshedAt = ((nowMs - offsetMs) / everyMs) * everyMs + offsetMs
        return startPositionMs + refreshedAt
    }

    @Test
    fun twoPlayersRefreshedAtDifferentMomentsReadAsTheirRealGap() {
        val a = PlayheadClock()
        val b = PlayheadClock()
        // b is really 50 ms behind a; each reports only every 260 ms, at different moments.
        var worst = 0L
        for (now in 1_000L..4_000L step 15) {
            val gap = a.read(reported(now, 5_000, 260, 0), now) - b.read(reported(now, 4_950, 260, 130), now)
            if (now > 1_600) worst = maxOf(worst, kotlin.math.abs(gap - 50))
        }
        assertTrue("worst error $worst ms", worst <= 15)
    }

    @Test
    fun aPositionStandingStillIsNotSteady() {
        val clock = PlayheadClock()
        clock.read(1_000, 0)
        clock.read(1_000, 200)
        clock.read(1_010, 300) // ten milliseconds on in three hundred
        assertFalse(clock.isSteady)
        clock.read(1_270, 560)
        assertTrue(clock.isSteady)
        assertEquals(3, clock.changes)
    }
}
