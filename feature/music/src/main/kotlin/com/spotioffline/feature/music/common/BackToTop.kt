package com.spotioffline.feature.music.common

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Where "Back to top" sits on a screen with the mini player: just above it, clear of the bottom navigation. */
fun Modifier.aboveMiniPlayer(): Modifier = navigationBarsPadding().padding(bottom = 132.dp)
