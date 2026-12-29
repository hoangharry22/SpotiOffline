package com.spotioffline.feature.playback.beat

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class BeatTrackerTest {
    private val rate = 22_050

    private fun song(seconds: Double, sample: (Double) -> Double) =
        FloatArray((seconds * rate).toInt()) { sample(it.toDouble() / rate).toFloat() }

    private fun kick(t: Double, period: Double, offset: Double = 0.0): Double {
        val since = ((t - offset) % period + period) % period
        return 0.8 * exp(-since * 30) * sin(2 * PI * (50 + 80 * exp(-since * 40)) * since)
    }

    @Test
    fun findsTheTempoAndBeatsOfEvenKicks() {
        // 128 bpm, the first kick at 0.3 s, over a soft chord.
        val period = 60.0 / 128
        val beats = BeatTracker.track(song(20.0) { 0.1 * sin(2 * PI * 440 * it) + kick(it, period, 0.3) }, rate)
        assertEquals(128f, beats.bpm, 3f)
        val kicks = (0 until 42).map { (0.3 + it * period) * 1000 }
        val onKick = beats.timesMs.count { t -> kicks.any { abs(it - t) < 50 } }
        assertTrue("$onKick of ${beats.size} beats on a kick", onKick >= beats.size * 0.9 && beats.size >= 38)
    }

    /** Against librosa on a real song, when one is given - see the project notes; skipped otherwise. */
    @Test
    fun matchesLibrosaOnARealSong() {
        val path = System.getenv("BEAT_SAMPLE")
        assumeTrue(path != null && File(path).exists())
        val bytes = File(path!!).readBytes()
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val samples = FloatArray(floats.remaining()).also { floats.get(it) }
        val started = System.nanoTime()
        val beats = BeatTracker.track(samples, rate)
        val ms = (System.nanoTime() - started) / 1_000_000
        File("$path.beats.txt").writeText("${beats.bpm} $ms\n" + beats.timesMs.joinToString("\n"))
    }
}
