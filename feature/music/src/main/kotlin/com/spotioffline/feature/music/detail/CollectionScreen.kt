package com.spotioffline.feature.music.detail

import com.spotioffline.core.model.toStorageKey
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
import com.spotioffline.feature.music.common.aboveMiniPlayer
import com.spotioffline.core.ui.component.BackToTopButton
import com.spotioffline.core.ui.component.rememberShowsBackToTop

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
    val showsBackToTop = rememberShowsBackToTop(listState)
    val isPlayingThis = state.isPlaying && parent != null && state.parent == parent
    val progresses by vm.playback.listProgresses.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = bottomPadding) {
            item {
                CollectionHeader(
                    title = title,
                    // Beside the song count, how long the whole list plays.
                    subtitle = tracks?.takeIf { it.isNotEmpty() }?.let { "$subtitle • ${totalLength(it.sumOf { t -> t.durationMs })}" } ?: subtitle,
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
            // A list left part way, and not the one playing now, offers to be taken up again where it stopped.
            if (parent != null && state.parent != parent) {
                val progress = progresses[parent.toStorageKey()]
                val track = progress?.let { tracksById[it.currentTrackId] }
                if (progress != null && track != null) {
                    item(key = "continue") { ContinueCard(track, progress.positionMs) { vm.playback.resumeList(parent) } }
                }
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
        BackToTopButton(
            showsBackToTop,
            stringResource(R.string.back_to_top),
            { scope.launch { listState.animateScrollToItem(0) } },
            Modifier.align(Alignment.BottomCenter).aboveMiniPlayer(),
        )
    }
}

/** Where a list was left: the song part way through and how far, with a button that takes it up again just there. */
@Composable
private fun ContinueCard(track: Track, positionMs: Long, onContinue: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .background(SpotiTheme.colors.surfaceHighlight)
            .clickable(onClick = onContinue)
            .padding(10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        com.spotioffline.core.ui.component.CoverImage(track.coverArtUri, Modifier.size(48.dp))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.continue_list), style = SpotiTheme.type.caption, color = SpotiTheme.colors.accent)
            Text(track.title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(
                "${clock(positionMs)} / ${clock(track.durationMs)}",
                style = SpotiTheme.type.caption,
                color = SpotiTheme.colors.textSecondary,
            )
        }
        androidx.compose.foundation.layout.Box(
            Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(SpotiTheme.colors.accent),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.material3.Icon(SpotiIcons.Play, stringResource(R.string.continue_list), Modifier.size(22.dp), tint = SpotiTheme.colors.onAccent)
        }
    }
}

private fun clock(ms: Long): String = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/** How long [ms] lasts, to the minute: "1 hr 30 min", or "45 min" under an hour. */
@Composable
private fun totalLength(ms: Long): String {
    val minutes = ((ms + 30_000) / 60_000).coerceAtLeast(1)
    return if (minutes >= 60) stringResource(R.string.length_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.length_minutes, minutes)
}
