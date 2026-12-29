package com.spotioffline.feature.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioSpectrumTest {
    private val rate = 44_100
    private val bufferFrames = 1152
    private val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(C.ENCODING_PCM_16BIT)
        .setChannelCount(1).setSampleRate(rate).build()

    @Before
    fun setUp() {
        AudioSpectrum.reset()
        AudioSpectrum.enabled = true
    }

    /** Plays [seconds] of [sample] through the spectrum, counting the buffers read back as beats. */
    private fun beatsIn(seconds: Double, sample: (t: Double) -> Double): Int {
        var beats = 0
        val out = FloatArray(AudioSpectrum.BANDS + 1)
        var frame = 0L
        while (frame < seconds * rate) {
            val buffer = ByteBuffer.allocate(bufferFrames * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until bufferFrames) {
                val v = sample((frame + i).toDouble() / rate).coerceIn(-1.0, 1.0)
                buffer.putShort((v * 32000).toInt().toShort())
            }
            buffer.flip()
            val timeUs = frame * 1_000_000 / rate
            AudioSpectrum.onBuffer(buffer, timeUs, format)
            AudioSpectrum.onPosition(timeUs)
            AudioSpectrum.read(out)
            if (out[AudioSpectrum.BANDS] > 0f) beats++
            frame += bufferFrames
        }
        return beats
    }

    private val random = Random(1)

    /** A pad of mid and high notes, swelling slowly, with a little noise: music with no drum. */
    private fun pad(t: Double, swell: Boolean): Double {
        val level = if (swell) 0.1 + 0.25 * (t / 8.0) else 0.2
        return level * (sin(2 * PI * 440 * t) + 0.6 * sin(2 * PI * 660 * t) + 0.4 * sin(2 * PI * 1320 * t)) / 2 +
            0.02 * (random.nextDouble() * 2 - 1)
    }

    /** A kick every [period] seconds: a pitch-dropping thump around 60 Hz, dying in a tenth of a second. */
    private fun kick(t: Double, period: Double): Double {
        val since = t % period
        return 0.8 * exp(-since * 30) * sin(2 * PI * (50 + 80 * exp(-since * 40)) * since)
    }

    @Test
    fun aSwellingPadWithNoDrumIsNoBeat() {
        assertEquals(0, beatsIn(8.0) { pad(it, swell = true) })
    }

    @Test
    fun fastEvenKicksAreEachABeat() {
        // 160 beats a minute for 8 seconds: 22 kicks, the first at 0.
        val beats = beatsIn(8.0) { pad(it, swell = false) + kick(it, 0.375) }
        assertTrue("found $beats of 22", beats in 20..23)
    }

    @Test
    fun kicksOverAHeldBassNoteAreStillFound() {
        val beats = beatsIn(8.0) { 0.3 * sin(2 * PI * 82 * it) + pad(it, swell = false) + kick(it, 0.5) }
        // 17 kicks, the first at 0 and the last as the 8 seconds end.
        assertTrue("found $beats of 17", beats in 15..18)
    }
}
