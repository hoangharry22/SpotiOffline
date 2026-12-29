package com.spotioffline.feature.music.player

import androidx.compose.runtime.LaunchedEffect
import com.spotioffline.feature.playback.beat.BeatMaps
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil3.request.ImageRequest
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.height
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.model.RepeatMode
import com.spotioffline.core.ui.color.rememberCoverColor
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.PlayButton
import com.spotioffline.core.ui.component.SeekBar
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.LocalMusicActions
import com.spotioffline.feature.music.common.formatDuration
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The full-screen player: cover-tinted gradient, swipeable cover, seek bar and every transport control. */
@Composable
fun NowPlayingScreen(vm: MusicViewModel, onClose: () -> Unit, onOpenQueue: () -> Unit, onOpenLyrics: () -> Unit) {
    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()
    val sleep by vm.playback.sleepTimer.collectAsStateWithLifecycle()
    val track = state.currentTrackId?.let(tracksById::get) ?: return
    val parent = state.parent
    val parentName by remember(parent) { parent?.let(vm.library::collectionName) ?: flowOf(null) }.collectAsStateWithLifecycle(null)

    val tint by animateColorAsState(rememberCoverColor(track.coverArtUri), label = "playerTint")
    var seekingTo by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    // How far the player is pulled down; let go past a quarter of the screen and it shrinks to the mini player.
    val pull = remember { Animatable(0f) }
    var sleepOptionsOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            // Watches the finger before the pull moves the player, so it reads the drag in screen terms.
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(0f)) }
                    },
                    onDragEnd = {
                        // A short flick down is enough, as is a slow pull past an eighth of the screen.
                        val flung = tracker.calculateVelocity().y > 800f && pull.value > 24.dp.toPx()
                        if (flung || pull.value > size.height / 8f) onClose()
                        else scope.launch { pull.animateTo(0f) }
                    },
                    onDragCancel = { scope.launch { pull.animateTo(0f) } },
                )
            }
            .graphicsLayer { translationY = pull.value }
            .background(Brush.verticalGradient(0f to tint, 0.75f to Color(0xFF121212)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotiIconButton(SpotiIcons.ChevronDown, stringResource(R.string.close), onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(if (parent == null) R.string.now_playing else R.string.playing_from).uppercase(),
                    style = SpotiTheme.type.label,
                    color = SpotiTheme.colors.textSecondary,
                )
                parentName?.let {
                    Text(it, style = SpotiTheme.type.label, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            SpotiIconButton(SpotiIcons.Timer, stringResource(R.string.sleep_timer), { sleepOptionsOpen = true }, active = sleep.isActive)
        }

        Spacer(Modifier.weight(1f))
        val visualizer by vm.visualizerEnabled
        // The song's beats, worked out in the background the first time it plays - and the next song's after.
        val beatContext = LocalContext.current
        val nextPath = state.queue.getOrNull(state.currentQueueIndex + 1)?.trackId?.let(tracksById::get)?.path
        LaunchedEffect(track.path, visualizer) {
            if (visualizer) BeatMaps.request(beatContext, track.path, nextPath)
        }
        val beatMap by BeatMaps.current.collectAsStateWithLifecycle()
        val beats = beatMap?.takeIf { it.first == track.path }?.second
        val spectrum = rememberSpectrum(running = visualizer && state.isPlaying, beats = beats)
        // The bars and the glow take the cover's colour, lifted so they read on the dark background.
        val glow = lerp(tint, Color.White, 0.35f)
        // Decoded at a quarter over the size shown, so the beat's scaling up stays sharp instead of stretching it.
        val context = LocalContext.current
        val density = LocalDensity.current
        val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
        val sharpCover = remember(track.coverArtUri) {
            track.coverArtUri?.let { uri ->
                val side = with(density) { (screenWidth * 1.25f).roundToPx() }.coerceAtMost(1600)
                ImageRequest.Builder(context).data(uri).size(side, side).build()
            }
        }
        CoverImage(
            sharpCover,
            Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth(if (visualizer) 0.9f else 1f)
                .aspectRatio(1f)
                .graphicsLayer {
                    val beat = 1f + spectrum.pulse * 0.08f
                    scaleX = beat
                    scaleY = beat
                }
                .drawBehind {
                    val pulse = spectrum.pulse
                    if (pulse > 0.01f) {
                        val spread = 10.dp.toPx()
                        drawRoundRect(
                            glow.copy(alpha = 0.25f + 0.4f * pulse),
                            topLeft = Offset(-spread, -spread),
                            size = Size(size.width + 2 * spread, size.height + 2 * spread),
                            cornerRadius = CornerRadius(14.dp.toPx()),
                        )
                    }
                }
                .graphicsLayer {
                    translationX = swipe.value
                    alpha = 1f - (abs(swipe.value) / 900f).coerceIn(0f, 0.6f)
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val dx = swipe.value
                            scope.launch {
                                when {
                                    dx < -200f -> vm.playback.skipToNext()
                                    dx > 200f -> vm.playback.skipToPreviousTrack()
                                }
                                swipe.animateTo(0f)
                            }
                        },
                        onHorizontalDrag = { _, amount -> scope.launch { swipe.snapTo(swipe.value + amount) } },
                    )
                },
            cornerRadius = 8.dp,
        )
        // The gap under the cover; while music plays the bars stand in its middle, as far from the cover as
        // from the title.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(
                visualizer && state.isPlaying,
                enter = androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut(),
            ) {
                SpectrumBars(spectrum, glow, Modifier.fillMaxWidth().height(44.dp))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, style = SpotiTheme.type.headline, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val actions = LocalMusicActions.current
            SpotiIconButton(SpotiIcons.MoreVertical, stringResource(R.string.more_options), { actions.openTrackOptions(track) })
        }

        val duration = state.durationMs.coerceAtLeast(1L)
        val position = seekingTo ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        SeekBar(
            fraction = position,
            onSeeking = { seekingTo = it },
            onSeek = {
                vm.playback.seekTo((it * duration).toLong())
                seekingTo = null
            },
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(formatDuration((position * duration).toLong()), style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(state.durationMs), style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            SpotiIconButton(SpotiIcons.Shuffle, stringResource(R.string.shuffle), { vm.playback.setShuffleEnabled(!state.shuffleEnabled) }, active = state.shuffleEnabled)
            SpotiIconButton(SpotiIcons.SkipPrevious, stringResource(R.string.previous), { vm.playback.skipToPrevious() }, size = 36.dp)
            PlayButton(
                isPlaying = state.isPlaying,
                onClick = { vm.playback.togglePlayPause() },
                size = 68.dp,
                container = Color.White,
                content = Color.Black,
                contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
            )
            SpotiIconButton(SpotiIcons.SkipNext, stringResource(R.string.next), { vm.playback.skipToNext() }, size = 36.dp)
            SpotiIconButton(
                if (state.repeatMode == RepeatMode.ONE) SpotiIcons.RepeatOne else SpotiIcons.Repeat,
                stringResource(R.string.repeat),
                { vm.playback.cycleRepeatMode() },
                active = state.repeatMode != RepeatMode.OFF,
            )
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            SpotiIconButton(SpotiIcons.Lyrics, stringResource(R.string.lyrics), onOpenLyrics)
            Spacer(Modifier.weight(1f))
            var visualizerOn by vm.visualizerEnabled
            SpotiIconButton(SpotiIcons.Visualizer, stringResource(R.string.visualizer), { visualizerOn = !visualizerOn }, active = visualizerOn)
            Spacer(Modifier.weight(1f))
            SpotiIconButton(SpotiIcons.Queue, stringResource(R.string.queue), onOpenQueue)
        }
    }

    if (sleepOptionsOpen) SleepTimerSheet(vm, track.coverArtUri, sleep) { sleepOptionsOpen = false }
}

