package com.spotioffline.feature.music.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.model.Track
import com.spotioffline.core.ui.color.rememberCoverColor
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.LyricsState
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** The current song's lyrics over its cover colour; synced lyrics follow the song and seek on a tap. */
@Composable
fun LyricsScreen(vm: MusicViewModel, track: Track, onClose: () -> Unit) {
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val offsets by vm.library.lyricsOffsetsMs.collectAsStateWithLifecycle()
    val offset = offsets[track.id] ?: 0
    val tint by animateColorAsState(rememberCoverColor(track.coverArtUri), label = "lyricsTint")

    var positionMs by remember { mutableLongStateOf(vm.playback.currentPositionMs()) }
    LaunchedEffect(track.id) {
        while (isActive) {
            positionMs = vm.playback.currentPositionMs()
            delay(120)
        }
    }

    Column(Modifier.fillMaxSize().background(tint).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotiIconButton(SpotiIcons.ChevronDown, stringResource(R.string.close), onClose)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(track.title, style = SpotiTheme.type.itemTitle, color = Color.White, maxLines = 1)
                Text(track.artist, style = SpotiTheme.type.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
            }
            Spacer(Modifier.width(48.dp))
        }
        when (val state = lyrics) {
            is LyricsState.Loading -> Unit
            is LyricsState.None -> Message(stringResource(R.string.lyrics_none))
            is LyricsState.Plain -> LazyColumn(contentPadding = PaddingValues(24.dp)) {
                item { Text(state.text, color = Color.White, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold) }
            }
            is LyricsState.Synced -> SyncedLyrics(state, positionMs + offset, onSeek = { vm.playback.seekTo((it - offset).coerceAtLeast(0)) })
        }
    }
}

@Composable
private fun SyncedLyrics(state: LyricsState.Synced, positionMs: Long, onSeek: (Long) -> Unit) {
    val lines = state.lines
    val current = remember(lines, positionMs) {
        lines.indexOfLast { it.time <= positionMs + 200 }
    }
    val list = rememberLazyListState()
    LaunchedEffect(current) {
        // Keep the line being sung about a third of the way down.
        if (current >= 0) list.animateScrollToItem(current, scrollOffset = -list.layoutInfo.viewportSize.height / 3)
    }
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 200.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val past = index < current
            val alpha by animateFloatAsState(if (index == current) 1f else if (past) 0.55f else 0.35f, label = "lineAlpha")
            Text(
                line.text.ifBlank { "♪" },
                color = if (index == current) Color.White else if (past) Color.White else Color.Black,
                fontSize = 26.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().alpha(alpha).clickable { onSeek(line.time) },
            )
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White.copy(alpha = 0.8f), style = SpotiTheme.type.body, modifier = Modifier.padding(32.dp))
    }
}
