package com.spotioffline.feature.music.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.ui.component.SectionHeader
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.playback.QueueEntry
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * The play queue: the current song, then what plays next, each draggable by its handle. A move is shown at
 * once and sent to the player when the drag ends.
 */
@Composable
fun QueueScreen(vm: MusicViewModel, onClose: () -> Unit) {
    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()

    // Local copy so a drag moves rows instantly; refreshed from the player whenever its queue changes.
    var entries by remember { mutableStateOf(state.queue) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.queue) { if (dragFrom == null) entries = state.queue }

    val current = state.currentQueueIndex
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        // Header items come first: subtract them to get queue positions.
        val offset = 2
        val f = from.index - offset
        val t = to.index - offset
        if (f !in entries.indices || t !in entries.indices || f <= current || t <= current) return@rememberReorderableLazyListState
        entries = entries.toMutableList().apply { add(t, removeAt(f)) }
    }

    Box(Modifier.fillMaxSize().background(SpotiTheme.colors.background).statusBarsPadding().navigationBarsPadding()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item(key = "top") {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpotiIconButton(SpotiIcons.ChevronDown, stringResource(R.string.close), onClose)
                    Text(stringResource(R.string.queue), style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary)
                }
            }
            item(key = "now") { SectionHeader(stringResource(R.string.now_playing)) }
            itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                ReorderableItem(reorder, key = entry.key, enabled = index > current) { dragging ->
                    QueueRow(vm, entry, tracksById[entry.trackId], index, current, dragging) {
                        Modifier.draggableHandle(
                            onDragStarted = { dragFrom = index },
                            onDragStopped = {
                                val from = dragFrom
                                val to = entries.indexOf(entry)
                                dragFrom = null
                                if (from != null && to >= 0 && from != to) vm.playback.moveQueueItem(from, to)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun sh.calvin.reorderable.ReorderableCollectionItemScope.QueueRow(
    vm: MusicViewModel,
    entry: QueueEntry,
    track: com.spotioffline.core.model.Track?,
    index: Int,
    current: Int,
    dragging: Boolean,
    handle: sh.calvin.reorderable.ReorderableCollectionItemScope.() -> Modifier,
) {
    if (track == null || index < current) return
    Column(Modifier.background(if (dragging) SpotiTheme.colors.surfaceHighlight else SpotiTheme.colors.background)) {
        if (index == current + 1) SectionHeader(stringResource(R.string.next_in_queue))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrackRow(
                title = track.title,
                subtitle = track.artist,
                coverModel = track.coverArtUri,
                isCurrent = index == current,
                onClick = { vm.playback.playQueueItem(entry.mediaItemIndex) },
                modifier = Modifier.weight(1f),
            )
            if (index > current) {
                Icon(SpotiIcons.ListView, null, tint = SpotiTheme.colors.textSecondary, modifier = handle().padding(16.dp))
            }
        }
    }
}
