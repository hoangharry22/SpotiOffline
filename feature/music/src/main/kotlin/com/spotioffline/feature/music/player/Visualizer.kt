package com.spotioffline.feature.music.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.spotioffline.feature.playback.AudioSpectrum
import com.spotioffline.feature.playback.beat.Beats
import kotlin.math.exp

/** The visualizer's smoothed bands and bass pulse, redrawn every frame while it runs. */
class SpectrumState {
    val bands = FloatArray(AudioSpectrum.BANDS)
    /** How hard the bass just hit, 0..1: what the cover pulses to. */
    var pulse by mutableFloatStateOf(0f)
        internal set
    /** Changes every frame, so whatever draws the bands is drawn again. */
    var frame by mutableIntStateOf(0)
        internal set
}

/**
 * Reads [AudioSpectrum] once a frame while [running], easing each band up fast and down slowly, as meters do.
 * While not running nothing is worked out, and the bands fall to rest.
 */
@Composable
fun rememberSpectrum(running: Boolean, beats: Beats?): SpectrumState {
    val state = remember { SpectrumState() }
    DisposableEffect(running) {
        AudioSpectrum.enabled = running
        onDispose { AudioSpectrum.enabled = false }
    }
    LaunchedEffect(running, beats) {
        val raw = FloatArray(AudioSpectrum.BANDS)
        var lastPositionMs = Long.MIN_VALUE
        var lastNanos = 0L
        var beatTarget = 0f
        while (true) {
            val nanos = withFrameNanos { it }
            // Easing by elapsed time, not by frame, so it moves alike at 60 and 120 frames a second.
            val dt = if (lastNanos == 0L) 1f / 60 else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
            lastNanos = nanos
            fun ease(perSecond: Float) = 1f - exp(-perSecond * dt)
            if (running) AudioSpectrum.read(raw) else raw.fill(0f)
            var moving = false
            for (i in state.bands.indices) {
                val target = raw[i]
                val current = state.bands[i]
                state.bands[i] = current + (target - current) * ease(if (target > current) 40f else 12f)
                if (state.bands[i] > 0.002f) moving = true
            }
            // The beat, worked out from the sound itself: jump straight up on a hit, then fall away quickly so
            // each kick reads as its own pulse.
            // The beat grid worked out from the whole song: a beat passed since the last frame sets where the pulse
            // heads, a little ahead of it so the swell peaks on the beat. It rises in a few frames - quick, but not a
            // jump, which reads as a stutter - and both fall away so each beat is its own swell.
            val positionMs = if (running) AudioSpectrum.mediaPositionMs?.invoke() else null
            if (positionMs != null && beats != null && beats.size > 0) {
                val aheadMs = positionMs + BEAT_LEAD_MS
                val previous = lastPositionMs
                // A seek, or the first frame: nothing has been passed.
                if (previous != Long.MIN_VALUE && aheadMs >= previous && aheadMs - previous < 400) {
                    var i = firstBeatAfter(beats, previous)
                    while (i < beats.size && beats.timesMs[i] <= aheadMs) {
                        beatTarget = maxOf(beatTarget, beats.strengths[i])
                        i++
                    }
                }
                lastPositionMs = aheadMs
            } else {
                lastPositionMs = Long.MIN_VALUE
            }
            state.pulse += (beatTarget - state.pulse) * ease(if (beatTarget > state.pulse) 45f else 9f)
            beatTarget *= 1f - ease(14f)
            state.frame++
            if (!running && !moving && state.pulse < 0.002f) break
        }
    }
    return state
}

/** How long before a beat the pulse starts, so that its quick rise peaks on the beat. */
private const val BEAT_LEAD_MS = 40L

/** The index of the first beat after [ms]. */
private fun firstBeatAfter(beats: Beats, ms: Long): Int {
    var lo = 0
    var hi = beats.size
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (beats.timesMs[mid] <= ms) lo = mid + 1 else hi = mid
    }
    return lo
}

/** The bands as rounded bars standing on the bottom edge, in [color]. */
@Composable
fun SpectrumBars(state: SpectrumState, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        state.frame
        val count = state.bands.size
        val slot = size.width / count
        val gap = 2.dp.toPx()
        val radius = CornerRadius(2.dp.toPx())
        val minHeight = 3.dp.toPx()
        for (i in 0 until count) {
            val h = minHeight + state.bands[i] * (size.height - minHeight)
            drawRoundRect(color, Offset(i * slot + gap / 2, size.height - h), Size(slot - gap, h), radius)
        }
    }
}
