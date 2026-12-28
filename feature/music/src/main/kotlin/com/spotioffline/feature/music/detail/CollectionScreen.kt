package com.spotioffline.feature.music.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
    extra: LazyListScope.() -> Unit = {},
) {
    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val favorites by vm.library.favoriteTrackIds.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val headerHeightPx = with(LocalDensity.current) { 360.dp.toPx() }
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / headerHeightPx).coerceIn(0f, 1f)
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
                        onMore = { vm.toggleFavorite(track.id) },
                        moreIcon = if (track.id in favorites) SpotiIcons.Heart else SpotiIcons.HeartOutline,
                        moreActive = track.id in favorites,
                    )
                }
            }
            extra()
        }
        // Compact bar that replaces the header once it has scrolled away.
        val tint = rememberCoverColor(coverModel)
        AnimatedVisibility(collapse > 0.85f, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().background(tint).statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(56.dp))
                    Text(title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        SpotiIconButton(SpotiIcons.Back, stringResource(R.string.back), onBack, modifier = Modifier.statusBarsPadding().padding(4.dp))
    }
}
