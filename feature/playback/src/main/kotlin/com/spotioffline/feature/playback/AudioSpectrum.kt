package com.spotioffline.feature.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The loudness of the playing sound in [BANDS] bands, low to high, for the player's visualizer - read from the
 * player's own audio, so it needs no recording permission. Nothing is worked out unless [enabled], which the
 * player screen turns on only while it shows.
 */
object AudioSpectrum {
    const val BANDS = 32
    private const val FFT_SIZE = 1024
    private const val HISTORY = 48
    private const val LOW_BINS = 16

    @Volatile var enabled = false

    /** Each worked-out frame and the moment of sound it belongs to, so what is drawn is what is heard. */
    private val times = LongArray(HISTORY)
    private val frames = Array(HISTORY) { FloatArray(BANDS + 1) }
    private val bandPeakDb = FloatArray(BANDS) { -20f }
    private val bandFloorDb = FloatArray(BANDS) { -60f }
    private val previousLowDb = FloatArray(LOW_BINS + 1) { -120f }
    private val olderLowDb = FloatArray(LOW_BINS + 1) { -120f }
    /** The low end's sudden rise over the last half second or so, for telling a hit from the ordinary churn. */
    private val recentFlux = FloatArray(20)
    private var fluxAt = 0
    private var lastBeatUs = Long.MIN_VALUE / 2
    private var count = 0
    private var next = 0
    private var lastTimeUs = Long.MIN_VALUE

    /** Where in the song the speaker is: the sink's playing position. */
    @Volatile private var heardUs = C.TIME_UNSET

    private val window = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / (FFT_SIZE - 1))).toFloat() }
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)

    /**
     * The sound heard now, into [out] ([BANDS] + 1 long): each band's level 0..1, then how hard a beat is hitting,
     * 0..1. Zeros when nothing has been worked out for this moment. Returns whether any was.
     */
    fun read(out: FloatArray): Boolean = synchronized(this) {
        val now = heardNowUs()
        var best = -1
        var bestTime = Long.MIN_VALUE
        for (i in 0 until count) {
            val t = times[i]
            if (t <= now && t > bestTime) { best = i; bestTime = t }
        }
        if (best < 0 || now - bestTime > 200_000) { out.fill(0f); return false }
        frames[best].copyInto(out)
        true
    }

    /**
     * The player reads the speaker's position only about four times a second while playing music alone, so between
     * readings it is carried forward by the clock - else what is drawn would stand still, then jump a quarter second.
     */
    internal fun onPosition(positionUs: Long) {
        heardUs = positionUs
        heardAtNanos = System.nanoTime()
    }

    @Volatile private var heardAtNanos = 0L

    private fun heardNowUs(): Long {
        val at = heardUs
        if (at == C.TIME_UNSET) return at
        // Never carried more than half a second: past that the player has stopped reading, so has stopped playing.
        val sinceUs = ((System.nanoTime() - heardAtNanos) / 1000).coerceIn(0, 500_000)
        return at + sinceUs
    }

    internal fun reset() = synchronized(this) { count = 0; next = 0; lastTimeUs = Long.MIN_VALUE; lastBeatUs = Long.MIN_VALUE / 2; recentFlux.fill(0f); previousLowDb.fill(-120f); olderLowDb.fill(-120f) }

    internal fun onBuffer(buffer: ByteBuffer, timeUs: Long, format: Format?) {
        if (!enabled || format == null) return
        // About 60 frames a second is plenty. (No frame yet: nothing to compare with - subtracting from MIN_VALUE overflows.)
        if (lastTimeUs != Long.MIN_VALUE && timeUs >= lastTimeUs && timeUs - lastTimeUs < 16_000) return
        val channels = format.channelCount.takeIf { it > 0 } ?: return
        val rate = format.sampleRate.takeIf { it > 0 } ?: return
        val bytes = when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        val b = buffer.duplicate().order(ByteOrder.nativeOrder())
        val frameBytes = bytes * channels
        val frames = minOf(FFT_SIZE, b.remaining() / frameBytes)
        if (frames < FFT_SIZE / 4) return
        val start = b.position()
        for (i in 0 until FFT_SIZE) {
            var sum = 0f
            if (i < frames) {
                for (ch in 0 until channels) {
                    val at = start + i * frameBytes + ch * bytes
                    sum += if (bytes == 2) b.getShort(at) / 32768f else b.getFloat(at)
                }
                sum /= channels
            }
            re[i] = sum * window[i]
            im[i] = 0f
        }
        fft(re, im)
        val bands = FloatArray(BANDS)
        val binHz = rate.toFloat() / FFT_SIZE
        // Band edges spaced evenly on a log scale over the bins from ~43 Hz to 16 kHz, each band at least one bin
        // wide, so the low bands - only a few bins apart - each have a bin of their own.
        val lastBin = (minOf(16_000f, rate / 2f) / binHz).toInt().coerceAtMost(FFT_SIZE / 2)
        var edge = 1
        for (band in 0 until BANDS) {
            val a = edge
            val z = maxOf(a + 1, lastBin.toFloat().pow((band + 1).toFloat() / BANDS).toInt()).coerceAtMost(FFT_SIZE / 2)
            edge = z
            var peak = 0f
            for (k in a until z) peak = maxOf(peak, sqrt(re[k] * re[k] + im[k] * im[k]))
            val db = 20 * log10(peak / (FFT_SIZE / 4f) + 1e-9f)
            // Each band measured against its own recent loudest and quietest, so a loud, dense mix - rock - still
            // moves the whole height rather than sitting near the top.
            bandPeakDb[band] = maxOf(db, bandPeakDb[band] - 0.25f)
            bandFloorDb[band] = minOf(db, bandFloorDb[band] + 0.12f)
            val range = maxOf(bandPeakDb[band] - bandFloorDb[band], 15f)
            val relative = ((db - bandFloorDb[band]) / range).coerceIn(0f, 1f)
            // Half how loud the band is, half how far over its recent level: a held bass note stands tall, and a
            // hit on top of it still jumps.
            val absolute = ((db + 6 * band / BANDS.toFloat() + 50f) / 50f).coerceIn(0f, 1f)
            bands[band] = 0.5f * absolute + 0.5f * relative
        }
        // The beat, found as an onset: a drum hit makes the low end - about 40 to 300 Hz - suddenly louder bin by
        // bin, while a held or swelling sound does not. That sudden rise (the spectral flux) is set against its own
        // last half second, so it follows fast, even kicks as well as sparse ones, in quiet songs and loud ones.
        val lowBins = (300f / binHz).toInt().coerceIn(2, LOW_BINS)
        var flux = 0f
        var lowEnergy = 0f
        for (k in 1..lowBins) {
            val power = re[k] * re[k] + im[k] * im[k]
            lowEnergy += power
            val db = 10 * log10(power / (FFT_SIZE / 4f).pow(2) + 1e-12f)
            // Against the louder of the last two frames: a held note wavers a little from frame to frame as it
            // falls across the window, which is no hit.
            val rise = db - maxOf(previousLowDb[k], olderLowDb[k])
            // The lowest bins - the kick's body - count double.
            if (rise > 0f) flux += if (k <= 3) 2 * rise else rise
            olderLowDb[k] = previousLowDb[k]
            previousLowDb[k] = db
        }
        val lowDb = 10 * log10(lowEnergy / (FFT_SIZE / 4f).pow(2) + 1e-12f)
        var mean = 0f
        for (v in recentFlux) mean += v
        mean /= recentFlux.size
        recentFlux[fluxAt] = flux
        fluxAt = (fluxAt + 1) % recentFlux.size
        val threshold = maxOf(mean * 1.6f, 10f)
        val isHit = flux > threshold && lowDb > -40f && timeUs - lastBeatUs > 110_000
        if (isHit) lastBeatUs = timeUs
        val beat = if (isHit) (0.55f + 0.45f * ((flux - threshold) / threshold)).coerceIn(0f, 1f) else 0f
        synchronized(this) {
            bands.copyInto(this.frames[next])
            this.frames[next][BANDS] = beat
            times[next] = timeUs
            next = (next + 1) % HISTORY
            if (count < HISTORY) count++
            lastTimeUs = timeUs
        }
    }

    /** In-place radix-2 FFT. */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val xr = re[i + k + len / 2]; val xi = im[i + k + len / 2]
                    val vr = xr * cr - xi * ci; val vi = xr * ci + xi * cr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/** Shows [AudioSpectrum] the sound on its way to the speaker, and where the speaker is in it. */
@OptIn(UnstableApi::class)
internal class SpectrumAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private var format: Format? = null

    override fun configure(config: AudioSink.AudioSinkConfig) {
        format = config.format
        super.configure(config)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        AudioSpectrum.onBuffer(buffer, presentationTimeUs, format)
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also { if (it != AudioSink.CURRENT_POSITION_NOT_SET) AudioSpectrum.onPosition(it) }

    override fun flush() {
        AudioSpectrum.reset()
        super.flush()
    }
}
