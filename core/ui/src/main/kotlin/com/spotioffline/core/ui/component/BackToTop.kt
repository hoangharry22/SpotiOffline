package com.spotioffline.core.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

/** Whether a list is away from its top and moving towards it: when "Back to top" is offered. */
@Composable
fun rememberShowsBackToTop(state: LazyListState): Boolean =
    rememberShowsBackToTop(state) { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }

/** [rememberShowsBackToTop], for a grid. */
@Composable
fun rememberShowsBackToTop(state: LazyGridState): Boolean =
    rememberShowsBackToTop(state) { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }

@Composable
private fun rememberShowsBackToTop(key: Any, position: () -> Pair<Int, Int>): Boolean {
    var scrollingUp by remember(key) { mutableStateOf(false) }
    var awayFromTop by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        var last = position()
        snapshotFlow(position).collect { now ->
            if (now != last) scrollingUp = now.first < last.first || (now.first == last.first && now.second < last.second)
            awayFromTop = now.first > 1
            last = now
        }
    }
    return scrollingUp && awayFromTop
}

/** The pill Spotify shows while scrolling up a long list; tapping it scrolls back to the top. */
@Composable
fun BackToTopButton(
    visible: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector = SpotiIcons.ArrowUp,
) {
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(SpotiTheme.colors.textPrimary)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(18.dp), tint = SpotiTheme.colors.background)
            Spacer(Modifier.width(6.dp))
            Text(label, style = SpotiTheme.type.label, color = SpotiTheme.colors.background)
        }
    }
}
