package com.spotioffline.feature.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioSpectrumTest {
    private val rate = 44_100
    private val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(C.ENCODING_PCM_16BIT)
        .setChannelCount(1).setSampleRate(rate).build()

    @Before
    fun setUp() {
        AudioSpectrum.reset()
        AudioSpectrum.enabled = true
    }

    @Test
    fun aLowToneLightsTheLowBandsAndNotTheHigh() {
        val out = FloatArray(AudioSpectrum.BANDS)
        var frame = 0L
        repeat(40) {
            val buffer = ByteBuffer.allocate(1152 * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until 1152) buffer.putShort((0.5 * sin(2 * PI * 80 * (frame + i) / rate) * 32000).toInt().toShort())
            buffer.flip()
            val timeUs = frame * 1_000_000 / rate
            AudioSpectrum.onBuffer(buffer, timeUs, format)
            AudioSpectrum.onPosition(timeUs)
            frame += 1152
        }
        assertTrue(AudioSpectrum.read(out))
        assertTrue("low ${out.take(6)} high ${out.takeLast(6)}", out.take(6).max() > out.takeLast(6).max())
    }
}
