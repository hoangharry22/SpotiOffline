package com.spotioffline.feature.music.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.spotioffline.core.ui.component.ConfirmDialog
import kotlin.math.roundToInt
import androidx.compose.runtime.derivedStateOf
import com.spotioffline.core.ui.component.BackToTopButton
import com.spotioffline.core.ui.component.rememberShowsBackToTop
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import androidx.compose.ui.draw.alpha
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
 * The play queue in play order: what has already played, the current song, then what plays next. Any song
 * but the current one can be dragged by its handle - a played song dragged below the current one plays
 * again - and a played song can be sent straight to play next. A move is shown at once and sent to the
 * player when the drag ends. The list opens on the current song.
 */
@Composable
fun QueueScreen(vm: MusicViewModel, onClose: () -> Unit) {
    val state by vm.playbackStill.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()

    // Local copy so a drag moves rows instantly; refreshed from the player whenever its queue changes.
    var entries by remember { mutableStateOf(state.queue) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.queue) { if (dragFrom == null) entries = state.queue }

    val current = state.currentQueueIndex
    // While dragging, the current song's place in the local copy, so the section headers follow the drag.
    val currentKey = state.queue.getOrNull(current)?.key
    val shownCurrent = entries.indexOfFirst { it.key == currentKey }.takeIf { it >= 0 } ?: current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (current + HEADER_ITEMS).coerceAtLeast(0))
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val f = from.index - HEADER_ITEMS
        val t = to.index - HEADER_ITEMS
        if (f !in entries.indices || t !in entries.indices || entries[f].key == currentKey || entries[t].key == currentKey) {
            return@rememberReorderableLazyListState
        }
        entries = entries.toMutableList().apply { add(t, removeAt(f)) }
    }

    // Offered once the playing song's row has scrolled out of sight, in either direction.
    val currentRow = shownCurrent + HEADER_ITEMS
    val showsJump by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.let { rows -> rows.isNotEmpty() && rows.none { it.index == currentRow } } }
    }
    val scope = rememberCoroutineScope()
    // The song whose removal waits on the user's yes, after its row was swiped open and its Remove tapped.
    var removing by remember { mutableStateOf<QueueEntry?>(null) }
    Box(Modifier.fillMaxSize().background(SpotiTheme.colors.background).statusBarsPadding().navigationBarsPadding()) {
    Column(Modifier.fillMaxSize()) {
        // The player shrunk to a bar on top; tapping it goes back to the full player.
        PlayerBar(vm, onClick = onClose, modifier = Modifier.padding(top = 8.dp).pullDownToClose(onClose))
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item(key = "top") {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpotiIconButton(SpotiIcons.ChevronDown, stringResource(R.string.close), onClose)
                    Text(stringResource(R.string.queue), style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary)
                }
            }
            itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                val isCurrent = entry.key == currentKey
                ReorderableItem(reorder, key = entry.key, enabled = !isCurrent) { dragging ->
                    QueueRow(
                        vm = vm,
                        entry = entry,
                        track = tracksById[entry.trackId],
                        header = when {
                            dragging -> null
                            index == 0 && shownCurrent > 0 -> R.string.queue_played
                            index == shownCurrent -> R.string.now_playing
                            index == shownCurrent + 1 -> R.string.next_in_queue
                            else -> null
                        },
                        isCurrent = isCurrent,
                        isPlayed = index < shownCurrent,
                        dragging = dragging,
                        onPlayNext = { vm.playback.moveQueueItem(index, current) },
                        // Only the songs still to come can be swiped away.
                        onRemove = if (index > shownCurrent) ({ removing = entry }) else null,
                    ) {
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
    BackToTopButton(
        showsJump,
        stringResource(R.string.back_to_now_playing),
        { scope.launch { listState.animateScrollToItem(currentRow) } },
        Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        icon = SpotiIcons.Music,
    )
    }
    removing?.let { entry ->
        val title = tracksById[entry.trackId]?.title.orEmpty()
        ConfirmDialog(
            title = stringResource(R.string.queue_remove_title),
            message = stringResource(R.string.queue_remove_message, title),
            confirm = stringResource(R.string.queue_remove),
            cancel = stringResource(R.string.cancel),
            // By its key, in case the queue moved while the dialog was up.
            onConfirm = { state.queue.firstOrNull { it.key == entry.key }?.let { vm.playback.removeQueueItem(it.mediaItemIndex) } },
            onDismiss = { removing = null },
        )
    }
}

/** Items above the queue's rows in the list: the top bar. */
private const val HEADER_ITEMS = 1

@Composable
private fun sh.calvin.reorderable.ReorderableCollectionItemScope.QueueRow(
    vm: MusicViewModel,
    entry: QueueEntry,
    track: com.spotioffline.core.model.Track?,
    header: Int?,
    isCurrent: Boolean,
    isPlayed: Boolean,
    dragging: Boolean,
    onPlayNext: () -> Unit,
    onRemove: (() -> Unit)?,
    handle: sh.calvin.reorderable.ReorderableCollectionItemScope.() -> Modifier,
) {
    if (track == null) return
    Column(Modifier.background(if (dragging) SpotiTheme.colors.surfaceHighlight else SpotiTheme.colors.background)) {
        if (header != null) SectionHeader(stringResource(header))
        SwipeToRemove(onRemove) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.background(if (dragging) SpotiTheme.colors.surfaceHighlight else SpotiTheme.colors.background)
                .alpha(if (isPlayed && !dragging) 0.6f else 1f),
        ) {
            TrackRow(
                title = track.title,
                subtitle = track.artist,
                coverModel = track.coverArtUri,
                isCurrent = isCurrent,
                onClick = { vm.playback.playQueueItem(entry.mediaItemIndex) },
                modifier = Modifier.weight(1f),
            )
            if (isPlayed) {
                SpotiIconButton(SpotiIcons.PlayNext, stringResource(R.string.action_play_next), onPlayNext)
            }
            // Played songs move by their Play next button instead.
            if (!isCurrent && !isPlayed) {
                Icon(SpotiIcons.DragHandle, null, tint = SpotiTheme.colors.textSecondary, modifier = handle().padding(16.dp))
            }
        }
        }
    }
}

/** How far a row swipes open to show its Remove button. */
private val REMOVE_WIDTH = 88.dp

/**
 * A row that swipes left to show a Remove button behind it, which calls [onRemove] - the caller asks before anything
 * is removed - and closes again. Swiped past half the button it stays open, else it springs back. Without [onRemove]
 * it does not swipe.
 */
@Composable
private fun SwipeToRemove(onRemove: (() -> Unit)?, content: @Composable () -> Unit) {
    if (onRemove == null) { content(); return }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val open = with(density) { REMOVE_WIDTH.toPx() }
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Row(
            Modifier.align(Alignment.CenterEnd).width(REMOVE_WIDTH).fillMaxHeight().background(SpotiTheme.colors.error)
                .clickable {
                    onRemove()
                    scope.launch { offset.animateTo(0f) }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(SpotiIcons.Delete, null, tint = Color.White)
                Text(stringResource(R.string.queue_remove), style = SpotiTheme.type.caption, color = Color.White)
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scope.launch { offset.animateTo(if (offset.value < -open / 2) -open else 0f) } },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, dx ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + dx).coerceIn(-open, 0f)) }
                    }
                },
        ) { content() }
    }
}
