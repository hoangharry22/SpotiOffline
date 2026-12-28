package com.spotioffline.feature.music.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.spotioffline.core.ui.theme.SpotiTheme

/** A strip behind the status bar so scrolled content never runs under the clock and battery. */
@Composable
fun StatusBarScrim(modifier: Modifier = Modifier, color: Color = SpotiTheme.colors.background) {
    Box(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(color))
}
