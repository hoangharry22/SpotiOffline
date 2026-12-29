package com.spotioffline.feature.music.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.spotioffline.feature.playback.AudioSpectrum
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** The full player's visualizer looks; each comes over a glow that breathes with the music. */
enum class VisualizerStyle { Wave, Bars, Ring }

/** The visualizer's smoothed bands, loudness and clock, redrawn every frame while it runs. */
class SpectrumState {
    val bands = FloatArray(AudioSpectrum.BANDS)
    /** Overall loudness 0..1, the bass weighed heavier: what the glow breathes with. */
    var level = 0f
        internal set
    /** Seconds the music has played under the visualizer: what drifts the glow and waves and turns the record. */
    var time = 0f
        internal set
    /** Changes every frame, so whatever draws from this is drawn again. */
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
        var lastNanos = 0L
        while (true) {
            val nanos = withFrameNanos { it }
            // Easing by elapsed time, not by frame, so it moves alike at 60 and 120 frames a second.
            val dt = if (lastNanos == 0L) 1f / 60 else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
            lastNanos = nanos
            fun ease(perSecond: Float) = 1f - exp(-perSecond * dt)
            if (running) AudioSpectrum.read(raw) else raw.fill(0f)
            var moving = false
            var low = 0f
            var all = 0f
            for (i in state.bands.indices) {
                val target = raw[i]
                val current = state.bands[i]
                state.bands[i] = current + (target - current) * ease(if (target > current) 40f else 12f)
                if (state.bands[i] > 0.002f) moving = true
                if (i < 8) low += state.bands[i]
                all += state.bands[i]
            }
            val loud = 0.6f * low / 8 + 0.4f * all / state.bands.size
            state.level += (loud - state.level) * ease(if (loud > state.level) 20f else 4f)
            if (running) state.time += dt
            state.frame++
            if (!running && !moving && state.level < 0.002f) break
        }
    }
    return state
}

/** Big soft spots of [color] drifting behind the player, brighter and wider as the music swells. */
fun Modifier.ambientGlow(state: SpectrumState, color: Color, visible: () -> Float): Modifier = drawBehind {
    state.frame
    val shown = visible()
    if (shown <= 0f) return@drawBehind
    val t = state.time
    val level = state.level
    val w = size.width
    val h = size.height
    // Where each spot rests, as fractions of the screen, and how strong it is.
    val spots = arrayOf(floatArrayOf(0.25f, 0.22f, 1f), floatArrayOf(0.8f, 0.42f, 0.8f), floatArrayOf(0.35f, 0.72f, 0.7f))
    spots.forEachIndexed { i, s ->
        val center = Offset(
            w * (s[0] + 0.12f * sin(t * 0.3f + i * 2.1f)),
            h * (s[1] + 0.06f * cos(t * 0.23f + i * 1.3f)),
        )
        val radius = w * (0.55f + 0.25f * level)
        val alpha = shown * s[2] * (0.22f + 0.45f * level)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center, radius), radius, center)
    }
}

/** The bands as soft layered waves rising from the bottom edge. */
@Composable
fun SpectrumWave(state: SpectrumState, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        state.frame
        val bands = state.bands
        val t = state.time
        val path = Path()
        for (layer in 0 until 3) {
            path.reset()
            path.moveTo(0f, size.height)
            val steps = 48
            var px = 0f
            var py = size.height
            for (s in 0..steps) {
                val x = size.width * s / steps
                val f = s.toFloat() / steps * (bands.size - 1)
                val i = f.toInt().coerceAtMost(bands.size - 2)
                val v = bands[i] + (bands[i + 1] - bands[i]) * (f - i)
                val sway = 0.65f + 0.35f * sin(x / size.width * 7f + t * (1.6f + layer * 0.7f) + layer * 2f)
                val y = size.height - 4.dp.toPx() - v * size.height * 0.92f * (1f - layer * 0.22f) * sway
                if (s == 0) path.lineTo(x, y) else path.quadraticTo(px, py, (px + x) / 2, (py + y) / 2)
                px = x; py = y
            }
            path.lineTo(size.width, py)
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path, color.copy(alpha = 0.5f - layer * 0.13f))
        }
    }
}

/** The bands as tall thin bars mirrored about the middle, each with a small bright cap. */
@Composable
fun SpectrumMirrorBars(state: SpectrumState, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        state.frame
        val count = state.bands.size
        val slot = size.width / count
        val bar = min(3.dp.toPx(), slot * 0.45f)
        val half = size.height / 2
        val minHalf = 1.5.dp.toPx()
        val cap = 2.dp.toPx()
        val radius = CornerRadius(bar / 2)
        for (i in 0 until count) {
            val v = state.bands[i]
            val hh = minHalf + v * (half - minHalf)
            val x = i * slot + (slot - bar) / 2
            drawRoundRect(color.copy(alpha = 0.55f + 0.45f * v), Offset(x, half - hh), Size(bar, hh * 2), radius)
            val shine = Color.White.copy(alpha = 0.35f + 0.55f * v)
            drawRoundRect(shine, Offset(x, half - hh), Size(bar, cap), radius)
            drawRoundRect(shine, Offset(x, half + hh - cap), Size(bar, cap), radius)
        }
    }
}

/**
 * The bands as rays around a round cover of [coverFraction] of this square's width: low notes at the top,
 * high ones down each side, so the ring is symmetric.
 */
@Composable
fun SpectrumRing(state: SpectrumState, color: Color, coverFraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawRing(state, color, coverFraction) }
}

private fun DrawScope.drawRing(state: SpectrumState, color: Color, coverFraction: Float) {
    state.frame
    val bands = state.bands
    val rays = bands.size * 2
    val c = center
    val inner = size.minDimension * coverFraction / 2 + 6.dp.toPx()
    val longest = size.minDimension / 2 - inner - 2.dp.toPx()
    val width = 3.dp.toPx()
    for (r in 0 until rays) {
        val band = if (r < bands.size) r else rays - 1 - r
        val v = bands[band]
        val angle = (r + 0.5f) / rays * 2 * PI.toFloat() - PI.toFloat() / 2
        val dir = Offset(cos(angle), sin(angle))
        val length = 3.dp.toPx() + v * longest
        drawLine(color.copy(alpha = 0.55f + 0.45f * v), c + dir * inner, c + dir * (inner + length), width, StrokeCap.Round)
    }
}
