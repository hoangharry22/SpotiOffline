package com.spotioffline.feature.music.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clip
import com.spotioffline.core.ui.component.CoverShape
import androidx.compose.runtime.LaunchedEffect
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
    var visualizer by vm.visualizerEnabled
    var style by vm.visualizerStyle
    val showsVisualizer = visualizer && state.isPlaying
    val spectrum = rememberSpectrum(running = showsVisualizer)
    // The visualizer takes the cover's colour, lifted so it reads on the dark background.
    val glow = lerp(tint, Color.White, 0.35f)
    val glowShown by animateFloatAsState(if (visualizer) 1f else 0f, tween(600), label = "glowShown")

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
            .ambientGlow(spectrum, tint) { glowShown }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        // Each edge icon is moved out by its blank margin, so its drawn edge lines up with the seek bar's end.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotiIconButton(SpotiIcons.ChevronDown, stringResource(R.string.close), onClose, Modifier.offset(x = (-18).dp))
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
            SpotiIconButton(SpotiIcons.Timer, stringResource(R.string.sleep_timer), { sleepOptionsOpen = true }, Modifier.offset(x = 15.dp), active = sleep.isActive)
        }

        Spacer(Modifier.weight(1f))
        // Swiping the cover sideways skips; it fades as it follows the finger.
        val swipeToSkip = Modifier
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
            }
        val ring = visualizer && style == VisualizerStyle.Ring
        if (ring) {
            // A record: the round cover turns while the music plays, inside a ring of rays.
            Box(Modifier.fillMaxWidth().aspectRatio(1f).coverHalo(spectrum, tint) { glowShown }.then(swipeToSkip), contentAlignment = Alignment.Center) {
                SpectrumRing(spectrum, glow, RING_COVER, Modifier.matchParentSize())
                Box(
                    Modifier
                        .fillMaxWidth(RING_COVER)
                        .aspectRatio(1f)
                        .graphicsLayer { spectrum.frame; rotationZ = spectrum.time * 12f }
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CoverImage(track.coverArtUri, Modifier.matchParentSize(), shape = CoverShape.Square)
                }
            }
        } else {
            CoverImage(
                track.coverArtUri,
                Modifier
                    .align(Alignment.CenterHorizontally)
                    // Smaller under the visualizer, leaving the wave and bars room to reach high.
                    .fillMaxWidth(if (visualizer) 0.8f else 1f)
                    .aspectRatio(1f)
                    .coverHalo(spectrum, tint) { glowShown }
                    .then(swipeToSkip),
                cornerRadius = 8.dp,
            )
        }
        // The wave or bars stand between the cover and the title, the same gap above and below them as above the
        // cover. Their room is kept while paused, so nothing shifts when the music stops.
        if (visualizer && !ring) {
            Spacer(Modifier.weight(1f))
            val shown by animateFloatAsState(if (showsVisualizer) 1f else 0f, tween(300), label = "visualizerShown")
            val drawn = Modifier.height(VISUALIZER_HEIGHT).graphicsLayer { alpha = shown }
            if (style == VisualizerStyle.Wave) {
                SpectrumWave(spectrum, glow, Modifier.fillMaxWidth().then(drawn))
            } else {
                SpectrumMirrorBars(spectrum, glow, Modifier.fillMaxWidth().then(drawn))
            }
        }
        Spacer(Modifier.weight(1f))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, style = SpotiTheme.type.headline, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val actions = LocalMusicActions.current
            SpotiIconButton(SpotiIcons.MoreVertical, stringResource(R.string.more_options), { actions.openTrackOptions(track) }, Modifier.offset(x = 22.dp))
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

        // Previous and next sit halfway between the play button's edge and the edge icons' drawn inner edges, so the
        // gaps on either side of each look the same.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            val playSize = 68.dp
            // How far in from the edge the shuffle and repeat icons are drawn.
            val edgeIconWidth = 17.dp
            val skipOffset = (maxWidth / 2 - (edgeIconWidth + maxWidth / 2 - playSize / 2) / 2)
            SpotiIconButton(SpotiIcons.Shuffle, stringResource(R.string.shuffle), { vm.playback.setShuffleEnabled(!state.shuffleEnabled) }, Modifier.align(Alignment.CenterStart).offset(x = (-16).dp), active = state.shuffleEnabled)
            SpotiIconButton(SpotiIcons.SkipPrevious, stringResource(R.string.previous), { vm.playback.skipToPrevious() }, Modifier.offset(x = -skipOffset), size = 36.dp)
            PlayButton(
                isPlaying = state.isPlaying,
                onClick = { vm.playback.togglePlayPause() },
                size = playSize,
                container = Color.White,
                content = Color.Black,
                contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
            )
            SpotiIconButton(SpotiIcons.SkipNext, stringResource(R.string.next), { vm.playback.skipToNext() }, Modifier.offset(x = skipOffset), size = 36.dp)
            SpotiIconButton(
                if (state.repeatMode == RepeatMode.ONE) SpotiIcons.RepeatOne else SpotiIcons.Repeat,
                stringResource(R.string.repeat),
                { vm.playback.cycleRepeatMode() },
                Modifier.align(Alignment.CenterEnd).offset(x = 15.dp),
                active = state.repeatMode != RepeatMode.OFF,
            )
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            SpotiIconButton(SpotiIcons.Lyrics, stringResource(R.string.lyrics), onOpenLyrics, Modifier.offset(x = (-14).dp))
            Spacer(Modifier.weight(1f))
            // Each tap moves on to the next look, and past the last turns it off; the look's name shows a moment.
            var styleLabelAt by remember { mutableStateOf(0L) }
            Box(contentAlignment = Alignment.Center) {
                SpotiIconButton(
                    SpotiIcons.Visualizer,
                    stringResource(R.string.visualizer),
                    {
                        val styles = VisualizerStyle.entries
                        when {
                            !visualizer -> { visualizer = true; style = styles.first() }
                            style == styles.last() -> visualizer = false
                            else -> style = styles[style.ordinal + 1]
                        }
                        styleLabelAt = System.nanoTime()
                    },
                    active = visualizer,
                )
                var labelShown by remember { mutableStateOf(false) }
                LaunchedEffect(styleLabelAt) {
                    if (styleLabelAt == 0L) return@LaunchedEffect
                    labelShown = true
                    kotlinx.coroutines.delay(1400)
                    labelShown = false
                }
                androidx.compose.animation.AnimatedVisibility(
                    labelShown,
                    Modifier.align(Alignment.TopCenter).offset(y = (-28).dp).wrapContentWidth(unbounded = true),
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) {
                    val name = if (!visualizer) R.string.visualizer_off else when (style) {
                        VisualizerStyle.Wave -> R.string.visualizer_wave
                        VisualizerStyle.Bars -> R.string.visualizer_bars
                        VisualizerStyle.Ring -> R.string.visualizer_ring
                    }
                    Text(
                        stringResource(name),
                        style = SpotiTheme.type.caption,
                        color = Color.Black,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            SpotiIconButton(SpotiIcons.Queue, stringResource(R.string.queue), onOpenQueue, Modifier.offset(x = 14.dp))
        }
    }

    if (sleepOptionsOpen) SleepTimerSheet(vm, track.coverArtUri, sleep) { sleepOptionsOpen = false }
}

/** How much of the width the round cover takes inside the ring, leaving the rays room to reach far. */
private const val RING_COVER = 0.58f

/** How tall the wave and the mirrored bars stand. */
private val VISUALIZER_HEIGHT = 80.dp
