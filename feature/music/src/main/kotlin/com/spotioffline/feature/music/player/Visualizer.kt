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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.spotioffline.feature.playback.AudioSpectrum
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** The full player's visualizer looks; each comes over a glow that breathes with the music. */
enum class VisualizerStyle { Wave, Bars, Ring }

/** The visualizer's smoothed bands, loudness and clock, redrawn every frame while it runs. */
class SpectrumState {
    val bands = FloatArray(AudioSpectrum.BANDS)
    /** Overall loudness 0..1, the bass weighed heavier: what the glow breathes with. */
    var level = 0f
        internal set
    /** How hard the bass is hitting over its recent level, 0..1: what makes the glow flare. */
    var bass = 0f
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
        var slowLow = 0f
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
            // A flare is the bass rising over where it has been for the last half second or so.
            val lowNow = low / 8
            slowLow += (lowNow - slowLow) * ease(2f)
            val hit = ((lowNow - slowLow) * 4f).coerceIn(0f, 1f)
            state.bass += (hit - state.bass) * ease(if (hit > state.bass) 30f else 6f)
            if (running) state.time += dt
            state.frame++
            if (!running && !moving && state.level < 0.002f && state.bass < 0.002f) break
        }
    }
    return state
}

/**
 * Big soft spots of [color], lightened, drifting behind the player: added as light, so they show on a dark or a
 * deep-coloured background alike, growing with loudness and flaring on the bass.
 */
fun Modifier.ambientGlow(state: SpectrumState, color: Color, visible: () -> Float): Modifier = drawBehind {
    state.frame
    val shown = visible()
    if (shown <= 0f) return@drawBehind
    val t = state.time
    val level = state.level
    val bass = state.bass
    val light = lerp(color, Color.White, 0.35f)
    val w = size.width
    val h = size.height
    // Where each spot rests, as fractions of the screen, and how strong it is.
    val spots = arrayOf(
        floatArrayOf(0.2f, 0.18f, 1f), floatArrayOf(0.85f, 0.38f, 0.9f),
        floatArrayOf(0.3f, 0.62f, 0.85f), floatArrayOf(0.75f, 0.8f, 0.6f),
    )
    spots.forEachIndexed { i, s ->
        val center = Offset(w * (s[0] + 0.18f * sin(t * 0.35f + i * 2.1f)), h * (s[1] + 0.08f * cos(t * 0.27f + i * 1.3f)))
        val radius = w * (0.6f + 0.3f * level) * (1f + 0.25f * bass)
        val alpha = (shown * s[2] * (0.26f + 0.38f * level + 0.26f * bass)).coerceAtMost(1f)
        drawCircle(
            Brush.radialGradient(
                0f to light.copy(alpha = alpha), 0.5f to color.copy(alpha = alpha * 0.45f), 1f to color.copy(alpha = 0f),
                center = center, radius = radius,
            ),
            radius, center, blendMode = BlendMode.Screen,
        )
    }
}

/** A light around whatever this is drawn behind - the cover - brightening on the bass. */
fun Modifier.coverHalo(state: SpectrumState, color: Color, visible: () -> Float): Modifier = drawBehind {
    state.frame
    val shown = visible()
    if (shown <= 0f) return@drawBehind
    val bass = state.bass
    val inner = size.minDimension * 0.3f
    val radius = size.minDimension * (0.68f + 0.13f * bass)
    val light = lerp(color, Color.White, 0.5f)
    drawCircle(
        Brush.radialGradient(
            (inner / radius) to light.copy(alpha = shown * (0.42f + 0.3f * bass).coerceAtMost(1f)),
            1f to light.copy(alpha = 0f),
            center = center, radius = radius,
        ),
        radius, center, blendMode = BlendMode.Screen,
    )
}

/**
 * The bands as soft layered waves opening up and down from the middle line: the bass in the middle, where the wave is
 * fullest, the highs out towards the ends, which taper to the line. The halves sway a little out of step. At rest it
 * is a thin line.
 */
@Composable
fun SpectrumWave(state: SpectrumState, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        state.frame
        val bands = state.bands
        val t = state.time
        val mid = size.height / 2
        val half = size.height / 2
        val rest = 0.8.dp.toPx()
        val steps = 48
        val xs = FloatArray(steps + 1)
        val tops = FloatArray(steps + 1)
        val bottoms = FloatArray(steps + 1)
        val path = Path()
        for (layer in 0 until 3) {
            for (s in 0..steps) {
                val u = s.toFloat() / steps
                // Mirrored: the middle is the bass, which moves most, and the tapered ends the highs.
                val f = abs(u - 0.5f) * 2f * (bands.size - 1)
                val i = f.toInt().coerceAtMost(bands.size - 2)
                // Raised to a power, as the bars are, so a quiet stretch sits low and each hit swells well out.
                val v = (bands[i] + (bands[i + 1] - bands[i]) * (f - i)).pow(1.6f)
                // Floored at 0: sin(π) comes out a hair below it, and a fractional power of that is NaN.
                val taper = sin(PI.toFloat() * u).coerceAtLeast(0f).pow(0.6f)
                val a = v * half * (1f - layer * 0.22f) * taper
                xs[s] = size.width * u
                tops[s] = mid - rest - a * (0.85f + 0.15f * sin(u * 7f + t * (1.6f + layer * 0.7f) + layer * 2f))
                bottoms[s] = mid + rest + a * (0.85f + 0.15f * sin(u * 7f + t * (1.4f + layer * 0.6f) + layer * 2f + 1.3f))
            }
            path.reset()
            path.moveTo(xs[0], tops[0])
            for (s in 1..steps) path.quadraticTo(xs[s - 1], tops[s - 1], (xs[s - 1] + xs[s]) / 2, (tops[s - 1] + tops[s]) / 2)
            path.lineTo(xs[steps], bottoms[steps])
            for (s in steps downTo 1) path.quadraticTo(xs[s], bottoms[s], (xs[s] + xs[s - 1]) / 2, (bottoms[s] + bottoms[s - 1]) / 2)
            path.close()
            drawPath(path, lerp(color, Color.White, 0.1f + layer * 0.15f).copy(alpha = 0.5f - layer * 0.12f))
        }
    }
}

/**
 * The bands as many thin, nearly white bars mirrored both ways: the bass at either end, the highs meeting in the
 * middle, each reaching up and down from the centre line and resting as a dot.
 */
@Composable
fun SpectrumMirrorBars(state: SpectrumState, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        state.frame
        val bands = state.bands
        val count = MIRROR_BARS
        val slot = size.width / count
        val bar = slot * 0.42f
        val mid = size.height / 2
        val bright = lerp(color, Color.White, 0.85f).copy(alpha = 0.95f)
        for (i in 0 until count) {
            val k = if (i < count / 2) i else count - 1 - i
            val f = k.toFloat() / (count / 2 - 1) * (bands.size - 1)
            val j = f.toInt().coerceAtMost(bands.size - 2)
            val v = bands[j] + (bands[j + 1] - bands[j]) * (f - j)
            // Raised to a power, so loud bands shoot up and quiet ones sink to dots, as in a meter.
            val h = maxOf(bar, v.pow(1.6f) * size.height)
            drawRoundRect(bright, Offset(i * slot + (slot - bar) / 2, mid - h / 2), Size(bar, h), CornerRadius(bar / 2))
        }
    }
}

private const val MIRROR_BARS = 64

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
    // One colour, as the mirrored bars: near white with a touch of the cover's.
    val bright = lerp(color, Color.White, 0.85f).copy(alpha = 0.95f)
    for (r in 0 until rays) {
        val band = if (r < bands.size) r else rays - 1 - r
        val v = bands[band]
        val angle = (r + 0.5f) / rays * 2 * PI.toFloat() - PI.toFloat() / 2
        val dir = Offset(cos(angle), sin(angle))
        val length = 3.dp.toPx() + v * longest
        drawLine(bright, c + dir * inner, c + dir * (inner + length), width, StrokeCap.Round)
    }
}
