package com.spotioffline.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The app's fixed dark palette, modelled on a dark streaming-player look. */
@Immutable
data class SpotiColors(
    val background: Color = Color(0xFF121212),
    val surface: Color = Color(0xFF181818),
    val surfaceRaised: Color = Color(0xFF242424),
    val surfaceHighlight: Color = Color(0xFF2A2A2A),
    val placeholder: Color = Color(0xFF333333),
    val accent: Color = Color(0xFF1ED760),
    val accentPressed: Color = Color(0xFF1AB34F),
    val onAccent: Color = Color.Black,
    val textPrimary: Color = Color.White,
    val textSecondary: Color = Color(0xFFB3B3B3),
    val textMuted: Color = Color(0xFF7A7A7A),
    val divider: Color = Color(0xFF2E2E2E),
    val error: Color = Color(0xFFF15E6C),
)

val LocalSpotiColors = staticCompositionLocalOf { SpotiColors() }

/** Bright tile colours for genre and category cards, picked by a stable index. */
val TileColors = listOf(
    Color(0xFFE13300), Color(0xFF1E3264), Color(0xFF8D67AB), Color(0xFF148A08),
    Color(0xFFBA5D07), Color(0xFF503750), Color(0xFF0D73EC), Color(0xFFE8115B),
    Color(0xFF27856A), Color(0xFF477D95), Color(0xFFAF2896), Color(0xFF777777),
)

fun tileColorFor(key: String): Color = TileColors[(key.hashCode() and Int.MAX_VALUE) % TileColors.size]
