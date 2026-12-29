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
fun rememberSpectrum(running: Boolean): SpectrumState {
    val state = remember { SpectrumState() }
    DisposableEffect(running) {
        AudioSpectrum.enabled = running
        onDispose { AudioSpectrum.enabled = false }
    }
    LaunchedEffect(running) {
        val raw = FloatArray(AudioSpectrum.BANDS + 1)
        while (true) {
            withFrameNanos { }
            if (running) AudioSpectrum.read(raw) else raw.fill(0f)
            var moving = false
            for (i in state.bands.indices) {
                val target = raw[i]
                val current = state.bands[i]
                state.bands[i] = current + (target - current) * (if (target > current) 0.85f else 0.3f)
                if (state.bands[i] > 0.002f) moving = true
            }
            // The beat, worked out from the sound itself: jump straight up on a hit, then fall away quickly so
            // each kick reads as its own pulse.
            val hit = raw[AudioSpectrum.BANDS]
            state.pulse = if (hit > state.pulse) hit else state.pulse * 0.8f
            state.frame++
            if (!running && !moving && state.pulse < 0.002f) break
        }
    }
    return state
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
