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
        val raw = FloatArray(AudioSpectrum.BANDS)
        var bass = 0f
        var bassAverage = 0f
        while (true) {
            withFrameNanos { }
            if (running) AudioSpectrum.read(raw) else raw.fill(0f)
            var moving = false
            for (i in raw.indices) {
                val target = raw[i]
                val current = state.bands[i]
                state.bands[i] = current + (target - current) * (if (target > current) 0.6f else 0.12f)
                if (state.bands[i] > 0.002f) moving = true
            }
            val low = (state.bands[0] + state.bands[1] + state.bands[2] + state.bands[3]) / 4f
            bass += (low - bass) * 0.5f
            bassAverage += (bass - bassAverage) * 0.04f
            // A hit is the bass rising over its own recent level, not merely being loud.
            val hit = ((bass - bassAverage) * 4f).coerceIn(0f, 1f)
            state.pulse += (hit - state.pulse) * (if (hit > state.pulse) 0.7f else 0.15f)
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
