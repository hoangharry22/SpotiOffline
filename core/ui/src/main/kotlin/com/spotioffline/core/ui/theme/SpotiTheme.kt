package com.spotioffline.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** Wraps content in the app's colours and type, mapped onto Material 3 so stock components fit in too. */
@Composable
fun SpotiTheme(content: @Composable () -> Unit) {
    val colors = SpotiColors()
    val type = SpotiTypography()
    val scheme = darkColorScheme(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.background,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceRaised,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceRaised,
        surfaceContainerHighest = colors.surfaceHighlight,
        outline = colors.divider,
        error = colors.error,
    )
    CompositionLocalProvider(LocalSpotiColors provides colors, LocalSpotiTypography provides type) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object SpotiTheme {
    val colors: SpotiColors
        @Composable @ReadOnlyComposable get() = LocalSpotiColors.current
    val type: SpotiTypography
        @Composable @ReadOnlyComposable get() = LocalSpotiTypography.current
}
