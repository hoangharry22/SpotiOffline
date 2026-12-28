package com.spotioffline.feature.music.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.model.Track
import com.spotioffline.core.ui.color.rememberCoverColor
import com.spotioffline.core.ui.component.CollectionHeader
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.component.TrackRowPlaceholder
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.LocalMusicActions

/**
 * The shared layout of every collection: a cover-tinted header with Play and Shuffle, the songs, and
 * optional [extra] rows below them (an artist's albums). A compact top bar with the title fades in once
 * the header has scrolled away.
 */
@Composable
fun CollectionScreen(
    vm: MusicViewModel,
    title: String,
    subtitle: String,
    coverModel: Any?,
    tracks: List<Track>?,
    parent: PlaybackParent?,
    onBack: () -> Unit,
    bottomPadding: PaddingValues,
    circularCover: Boolean = false,
    numbered: Boolean = false,
    playlistId: Long? = null,
    headerActions: @Composable () -> Unit = {},
    extra: LazyListScope.() -> Unit = {},
) {
    val actions = LocalMusicActions.current
    val state by vm.playbackStill.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val headerHeightPx = with(LocalDensity.current) { 360.dp.toPx() }
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / headerHeightPx).coerceIn(0f, 1f)
        }
    }
    val scope = rememberCoroutineScope()
    // Whether the list is moving towards its top: compares each scroll position with the one before.
    var scrollingUp by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        var last = 0 to 0
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { now ->
            if (now != last) scrollingUp = now.first < last.first || (now.first == last.first && now.second < last.second)
            last = now
        }
    }
    val isPlayingThis = state.isPlaying && parent != null && state.parent == parent

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = bottomPadding) {
            item {
                CollectionHeader(
                    title = title,
                    subtitle = subtitle,
                    coverModel = coverModel,
                    isPlaying = isPlayingThis,
                    circularCover = circularCover,
                    collapseFraction = collapse,
                    onPlay = {
                        if (isPlayingThis) vm.playback.togglePlayPause() else tracks?.let { vm.play(it, 0, parent) }
                    },
                    actions = {
                        SpotiIconButton(
                            SpotiIcons.Shuffle,
                            stringResource(R.string.shuffle),
                            { tracks?.let { vm.shuffle(it, parent) } },
                            active = state.shuffleEnabled && state.parent == parent,
                        )
                        headerActions()
                    },
                )
            }
            if (tracks == null) {
                items(6) { TrackRowPlaceholder() }
            } else {
                itemsIndexed(tracks, key = { i, t -> "${t.id}:$i" }) { index, track ->
                    TrackRow(
                        title = track.title,
                        subtitle = if (numbered) track.artist else "${track.artist} • ${track.album}",
                        coverModel = track.coverArtUri,
                        index = if (numbered) index + 1 else null,
                        isCurrent = track.id == state.currentTrackId,
                        onClick = { vm.play(tracks, index, parent) },
                        onMore = { actions.openTrackOptions(track, playlistId) },
                    )
                }
            }
            extra()
        }
        // Compact bar that replaces the header once it has scrolled away.
        val tint = rememberCoverColor(coverModel)
        AnimatedVisibility(collapse > 0.85f, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().background(tint).statusBarsPadding()) {
                // As tall as the back button and its margin, so the title sits level with the arrow.
                Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(56.dp))
                    Text(title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        SpotiIconButton(SpotiIcons.Back, stringResource(R.string.back), onBack, modifier = Modifier.statusBarsPadding().padding(4.dp))

        // "Back to top": offered while scrolling up through the songs, as Spotify does.
        AnimatedVisibility(
            scrollingUp && listState.firstVisibleItemIndex > 1,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            // Near the thumb: just above the mini player and bottom navigation.
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottomPadding).padding(bottom = 12.dp),
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SpotiTheme.colors.textPrimary)
                    .clickable { scope.launch { listState.animateScrollToItem(0) } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SpotiIcons.ArrowUp, null, Modifier.size(18.dp), tint = SpotiTheme.colors.background)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.back_to_top), style = SpotiTheme.type.label, color = SpotiTheme.colors.background)
            }
        }
    }
}
