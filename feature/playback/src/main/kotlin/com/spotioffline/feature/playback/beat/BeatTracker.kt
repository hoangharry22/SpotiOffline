package com.spotioffline.feature.playback.beat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A song's beats: when each falls, in milliseconds from the start, and how strongly, 0..1. */
class Beats(val timesMs: IntArray, val strengths: FloatArray, val bpm: Float) {
    val size get() = timesMs.size
}

/**
 * Finds a whole song's beats from its sound, the way librosa's beat tracker does (after Ellis, 2007):
 * an onset strength envelope from a mel spectrogram's rises, the tempo from its autocorrelation weighed towards
 * 120 beats a minute, then dynamic programming for the beat times that best sit on onsets while keeping that tempo.
 */
object BeatTracker {
    private const val N_FFT = 2048
    private const val HOP = 512
    private const val MELS = 64
    private const val TIGHTNESS = 100.0

    /** [samples]: the song, mono, at [rate] - about 22 kHz is what this is tuned for. */
    fun track(samples: FloatArray, rate: Int): Beats {
        val onset = onsetStrength(samples, rate)
        val fps = rate.toDouble() / HOP
        if (onset.size < fps * 4) return Beats(IntArray(0), FloatArray(0), 0f)
        val bpm = tempo(onset, fps)
        val frames = beatFrames(onset, fps, bpm)
        val strengthOf = strengths(onset, frames)
        return Beats(
            // One frame later than the frame's centre: where librosa puts the same beats, checked on real songs.
            IntArray(frames.size) { ((frames[it] + 1) * 1000.0 / fps).roundToInt() },
            strengthOf,
            bpm.toFloat(),
        )
    }

    /** Per frame, how much the mel bands rose in decibels since the frame before, averaged. Frame t is centred on t * HOP. */
    internal fun onsetStrength(samples: FloatArray, rate: Int): DoubleArray {
        val frames = samples.size / HOP + 1
        val window = DoubleArray(N_FFT) { 0.5 - 0.5 * cos(2 * PI * it / N_FFT) }
        val mel = melFilters(rate)
        val re = DoubleArray(N_FFT)
        val im = DoubleArray(N_FFT)
        val power = DoubleArray(N_FFT / 2 + 1)
        val melDb = Array(frames) { DoubleArray(MELS) }
        var maxDb = -1e9
        for (t in 0 until frames) {
            val start = t * HOP - N_FFT / 2
            for (i in 0 until N_FFT) {
                val at = start + i
                re[i] = if (at in samples.indices) samples[at] * window[i] else 0.0
                im[i] = 0.0
            }
            fft(re, im)
            for (k in power.indices) power[k] = re[k] * re[k] + im[k] * im[k]
            for (m in 0 until MELS) {
                var e = 0.0
                val f = mel[m]
                for (k in f.first until f.first + f.second.size) e += f.second[k - f.first] * power[k]
                val db = 10 * log10(max(e, 1e-10))
                melDb[t][m] = db
                if (db > maxDb) maxDb = db
            }
        }
        // As librosa's power_to_db(ref=max, top_db=80).
        val floor = maxDb - 80
        val onset = DoubleArray(frames)
        for (t in 1 until frames) {
            var sum = 0.0
            for (m in 0 until MELS) {
                val rise = max(melDb[t][m], floor) - max(melDb[t - 1][m], floor)
                if (rise > 0) sum += rise
            }
            onset[t] = sum / MELS
        }
        return onset
    }

    /** Triangular mel filters, 30 Hz up to 11 kHz or the top of the sound: each as its first bin and weights. */
    private fun melFilters(rate: Int): Array<Pair<Int, DoubleArray>> {
        fun toMel(hz: Double) = 2595 * log10(1 + hz / 700)
        fun toHz(mel: Double) = 700 * (10.0.pow(mel / 2595) - 1)
        val top = min(11_000.0, rate / 2.0)
        val points = DoubleArray(MELS + 2) { toHz(toMel(30.0) + (toMel(top) - toMel(30.0)) * it / (MELS + 1)) }
        val binHz = rate.toDouble() / N_FFT
        return Array(MELS) { m ->
            val lo = points[m]; val mid = points[m + 1]; val hi = points[m + 2]
            val first = (lo / binHz).toInt() + 1
            val last = min((hi / binHz).toInt(), N_FFT / 2)
            val weights = DoubleArray(max(last - first + 1, 1)) { i ->
                val hz = (first + i) * binHz
                when {
                    hz <= lo || hz >= hi -> 0.0
                    hz <= mid -> (hz - lo) / (mid - lo)
                    else -> (hi - hz) / (hi - mid)
                }
            }
            first to weights
        }
    }

    /** The tempo, from the onset envelope's autocorrelation over 8-second windows, weighed towards 120 bpm. */
    internal fun tempo(onset: DoubleArray, fps: Double): Double {
        val size = (8 * fps).roundToInt()
        val lags = DoubleArray(size)
        val step = fps.roundToInt()
        var windows = 0
        var start = 0
        while (start + size <= onset.size) {
            var norm = 0.0
            for (i in start until start + size) norm += onset[i] * onset[i]
            if (norm > 0) {
                for (lag in 1 until size) {
                    var sum = 0.0
                    for (i in start until start + size - lag) sum += onset[i] * onset[i + lag]
                    lags[lag] += sum / norm
                }
                windows++
            }
            start += step
        }
        var best = 120.0
        var bestScore = Double.NEGATIVE_INFINITY
        for (lag in 1 until size) {
            val bpm = 60 * fps / lag
            if (bpm < 30 || bpm > 320) continue
            val prior = -0.5 * ((log2(bpm) - log2(120.0)) / 1.0).pow(2)
            val score = ln(1 + 1e6 * lags[lag] / max(windows, 1)) + prior
            if (score > bestScore) { bestScore = score; best = bpm }
        }
        return best
    }

    internal fun beatFrames(rawOnset: DoubleArray, fps: Double, bpm: Double): IntArray {
        val n = rawOnset.size
        // Normalised by its standard deviation.
        val mean = rawOnset.average()
        val std = sqrt(rawOnset.sumOf { (it - mean) * (it - mean) } / max(n - 1, 1)).takeIf { it > 0 } ?: 1.0
        val onset = DoubleArray(n) { rawOnset[it] / std }
        val period = fps * 60 / bpm
        val p = period.roundToInt()
        // Local score: the onsets smoothed by a Gaussian a 32nd of a beat wide.
        val kernel = DoubleArray(2 * p + 1) { exp(-0.5 * ((it - p) * 32.0 / period).pow(2)) }
        val local = DoubleArray(n)
        for (i in 0 until n) {
            var sum = 0.0
            for (k in kernel.indices) {
                val at = i + k - p
                if (at in 0 until n) sum += onset[at] * kernel[k]
            }
            local[i] = sum
        }
        // Each frame's best score as a beat: its own, plus the best earlier beat half a beat to two beats back,
        // less a penalty for straying from the tempo.
        val from = (-2 * period).roundToInt()
        val to = (-period / 2).roundToInt()
        val offsets = IntArray(to - from + 1) { from + it }
        val penalty = DoubleArray(offsets.size) { -TIGHTNESS * ln(-offsets[it] / period).pow(2) }
        val score = DoubleArray(n)
        val back = IntArray(n) { -1 }
        val localMax = local.max()
        var started = false
        for (i in 0 until n) {
            var best = Double.NEGATIVE_INFINITY
            var bestAt = -1
            for (j in offsets.indices) {
                val at = i + offsets[j]
                if (at < 0) continue
                val s = score[at] + penalty[j]
                if (s > best) { best = s; bestAt = at }
            }
            // Before the first onset of note there is no beat to link back to.
            if (!started && local[i] < 0.01 * localMax) { score[i] = local[i]; back[i] = -1; continue }
            started = true
            if (bestAt < 0) { score[i] = local[i]; back[i] = -1 } else { score[i] = local[i] + best; back[i] = bestAt }
        }
        // The last beat: the last peak of the score above half the median of its peaks.
        val peaks = (1 until n - 1).filter { score[it] > score[it - 1] && score[it] >= score[it + 1] }
        if (peaks.isEmpty()) return IntArray(0)
        val median = peaks.map { score[it] }.sorted()[peaks.size / 2]
        var last = peaks.last { score[it] >= 0.5 * median }
        val beats = ArrayList<Int>()
        while (last >= 0) { beats += last; last = back[last] }
        beats.reverse()
        return trim(beats, local)
    }

    /** Drops the weak beats at either end - before the music starts and after it stops. */
    private fun trim(beats: List<Int>, local: DoubleArray): IntArray {
        if (beats.isEmpty()) return IntArray(0)
        val hann = doubleArrayOf(0.25, 0.75, 1.0, 0.75, 0.25)
        val smooth = DoubleArray(beats.size) { i ->
            var s = 0.0
            for (k in hann.indices) {
                val at = i + k - 2
                if (at in beats.indices) s += local[beats[at]] * hann[k]
            }
            s
        }
        val threshold = 0.5 * sqrt(smooth.sumOf { it * it } / smooth.size)
        var a = 0
        var z = beats.size
        while (a < z && smooth[a] <= threshold) a++
        while (z > a && smooth[z - 1] <= threshold) z--
        return beats.subList(a, z).toIntArray()
    }

    /** How strongly each beat lands: the onset there against the song's strong onsets, 0.35..1. */
    private fun strengths(onset: DoubleArray, frames: IntArray): FloatArray {
        if (frames.isEmpty()) return FloatArray(0)
        val at = DoubleArray(frames.size) { i ->
            val f = frames[i]
            var peak = 0.0
            for (k in max(0, f - 2)..min(onset.size - 1, f + 2)) peak = max(peak, onset[k])
            peak
        }
        val strong = at.sorted()[(at.size * 0.9).toInt().coerceAtMost(at.size - 1)].takeIf { it > 0 } ?: 1.0
        return FloatArray(frames.size) { (0.35 + 0.65 * (at[it] / strong)).coerceIn(0.35, 1.0).toFloat() }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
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
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                val half = len / 2
                for (k in 0 until half) {
                    val xr = re[i + k + half] * cr - im[i + k + half] * ci
                    val xi = re[i + k + half] * ci + im[i + k + half] * cr
                    re[i + k + half] = re[i + k] - xr; im[i + k + half] = im[i + k] - xi
                    re[i + k] += xr; im[i + k] += xi
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
