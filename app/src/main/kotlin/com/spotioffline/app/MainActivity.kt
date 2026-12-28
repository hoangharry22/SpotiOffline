package com.spotioffline.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.model.Track
import com.spotioffline.feature.playback.PlaybackController
import com.spotioffline.feature.scanner.MediaScanner
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private val Background = Color(0xFF121212)
private val Surface = Color(0xFF181818)
private val Accent = Color(0xFF1ED760)
private val Secondary = Color(0xFFB3B3B3)

/**
 * Phase 1 shell: a single track list that proves the scanner and playback core work end to end.
 * The Spotify-style screens replace it in phase 3.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var playback: PlaybackController
    @Inject lateinit var scanner: MediaScanner

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasAudioAccess() =
        ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Always dark, like the rest of the app: light status bar icons on the dark background.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, onPrimary = Color.Black, background = Background, surface = Surface)) {
                var granted by remember { mutableStateOf(hasAudioAccess()) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    granted = hasAudioAccess()
                }
                LaunchedEffect(granted) { if (granted) scanner.requestScan() }
                Box(Modifier.fillMaxSize().background(Background).systemBarsPadding()) {
                    if (granted) {
                        LibraryScreen()
                    } else {
                        PermissionScreen {
                            val asks = buildList {
                                add(audioPermission)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            launcher.launch(asks.toTypedArray())
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PermissionScreen(onGrant: () -> Unit) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.grant_access), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.size(12.dp))
            Text(stringResource(R.string.grant_access_body), color = Secondary)
            Spacer(Modifier.size(24.dp))
            Button(onClick = onGrant) { Text(stringResource(R.string.grant)) }
        }
    }

    @Composable
    private fun LibraryScreen() {
        val content by library.tracks.collectAsStateWithLifecycle()
        val scanning by scanner.progress.collectAsStateWithLifecycle()
        val state by playback.playbackState.collectAsStateWithLifecycle()
        val tracks = (content as? LibraryContent.Ready)?.items

        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                if (scanning != null) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = { scanner.requestScan() }) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.rescan), tint = Color.White)
                    }
                }
            }
            when {
                tracks == null -> Centered(stringResource(R.string.scanning))
                tracks.isEmpty() -> Centered(stringResource(if (scanning != null) R.string.scanning else R.string.no_tracks))
                else -> LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                        TrackRow(track, isCurrent = track.id == state.currentTrackId) {
                            playback.playTracks(tracks, index)
                        }
                    }
                }
            }
            val current = tracks?.firstOrNull { it.id == state.currentTrackId }
            if (current != null) {
                MiniPlayer(current, state.isPlaying)
            }
        }
    }

    @Composable
    private fun Centered(text: String) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = Secondary) }
    }

    @Composable
    private fun TrackRow(track: Track, isCurrent: Boolean, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(track, 48)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = if (isCurrent) Accent else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = Secondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    @Composable
    private fun Cover(track: Track, sizeDp: Int) {
        AsyncImage(
            model = track.coverArtUri,
            contentDescription = null,
            modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF282828)),
        )
    }

    @Composable
    private fun MiniPlayer(track: Track, isPlaying: Boolean) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(track, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = Secondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            IconButton(onClick = { playback.skipToPrevious() }) { Text("⏮", color = Color.White) }
            IconButton(onClick = { playback.togglePlayPause() }) {
                if (isPlaying) {
                    Text("⏸", color = Color.White)
                } else {
                    Icon(Icons.Default.PlayArrow, stringResource(R.string.play), tint = Color.White)
                }
            }
            IconButton(onClick = { playback.skipToNext() }) { Text("⏭", color = Color.White) }
        }
    }
}
