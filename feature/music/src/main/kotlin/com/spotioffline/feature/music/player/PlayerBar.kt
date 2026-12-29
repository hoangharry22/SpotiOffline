package com.spotioffline.feature.music.player

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.ui.component.MiniPlayer
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R

/**
 * The mini player for the playing song, wherever it is shown: above the bottom navigation, and at the top
 * of the queue and lyrics, where tapping it goes back to the full player. Draws nothing while nothing plays.
 */
@Composable
fun PlayerBar(vm: MusicViewModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()
    val current = state.currentTrackId?.let(tracksById::get) ?: return
    MiniPlayer(
        title = current.title,
        artist = current.artist,
        coverModel = current.coverArtUri,
        isPlaying = state.isPlaying,
        progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f,
        onClick = onClick,
        onPlayPause = { vm.playback.togglePlayPause() },
        modifier = modifier,
        onPrevious = { vm.playback.skipToPrevious() },
        onNext = { vm.playback.skipToNext() },
        playLabel = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
        previousLabel = stringResource(R.string.previous),
        nextLabel = stringResource(R.string.next),
    )
}

/**
 * Closes the screen this mini player tops - the queue or the lyrics - when it is pulled down: a short flick or a
 * slow pull past a little way.
 */
fun Modifier.pullDownToClose(onClose: () -> Unit): Modifier = pointerInput(onClose) {
    val tracker = VelocityTracker()
    var pulled = 0f
    detectVerticalDragGestures(
        onDragStart = { tracker.resetTracking(); pulled = 0f },
        onVerticalDrag = { change, dy ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            pulled += dy
        },
        onDragEnd = {
            val flung = tracker.calculateVelocity().y > 800f && pulled > 12.dp.toPx()
            if (flung || pulled > 48.dp.toPx()) onClose()
        },
    )
}
