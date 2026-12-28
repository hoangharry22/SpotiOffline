package com.spotioffline.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.model.Track
import com.spotioffline.core.ui.component.BottomNav
import com.spotioffline.core.ui.component.BottomNavItem
import com.spotioffline.core.ui.component.MiniPlayer
import com.spotioffline.core.ui.component.PlayButton
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.component.TrackRowPlaceholder
import com.spotioffline.core.ui.gallery.ComponentGallery
import com.spotioffline.core.ui.gallery.GallerySample
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.playback.PlaybackController
import com.spotioffline.feature.scanner.MediaScanner
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Phase 2 shell: the track list and tab bar drawn with the design system, plus a component gallery.
 * The real Home, Search and Library screens replace the placeholders in phase 3.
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
        // Always dark: light system bar icons over the dark background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            SpotiTheme {
                var granted by remember { mutableStateOf(hasAudioAccess()) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    granted = hasAudioAccess()
                }
                LaunchedEffect(granted) { if (granted) scanner.requestScan() }
                Box(Modifier.fillMaxSize().background(SpotiTheme.colors.background)) {
                    if (granted) {
                        AppShell()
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
            Text(
                stringResource(R.string.grant_access),
                style = SpotiTheme.type.headline,
                color = SpotiTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.grant_access_body),
                style = SpotiTheme.type.body,
                color = SpotiTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            PlayButton(isPlaying = false, onClick = onGrant, contentDescription = stringResource(R.string.grant))
        }
    }

    @Composable
    private fun AppShell() {
        val content by library.tracks.collectAsStateWithLifecycle()
        val state by playback.playbackState.collectAsStateWithLifecycle()
        val tracks = (content as? LibraryContent.Ready)?.items
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var showGallery by rememberSaveable { mutableStateOf(false) }
        BackHandler(enabled = showGallery) { showGallery = false }

        Box(Modifier.fillMaxSize()) {
            when {
                showGallery -> ComponentGallery(
                    tracks.orEmpty().take(8).map { GallerySample(it.title, it.artist, it.coverArtUri) },
                )
                tab == 0 -> SongsScreen(tracks, state.currentTrackId) { showGallery = true }
                else -> Placeholder()
            }
            Column(Modifier.align(Alignment.BottomCenter)) {
                val current = tracks?.firstOrNull { it.id == state.currentTrackId }
                if (current != null) {
                    MiniPlayer(
                        title = current.title,
                        artist = current.artist,
                        coverModel = current.coverArtUri,
                        isPlaying = state.isPlaying,
                        progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f,
                        onClick = {},
                        onPlayPause = { playback.togglePlayPause() },
                        playLabel = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                    )
                }
                BottomNav(
                    items = listOf(
                        BottomNavItem(stringResource(R.string.tab_home), SpotiIcons.HomeOutline, SpotiIcons.Home),
                        BottomNavItem(stringResource(R.string.tab_search), SpotiIcons.Search),
                        BottomNavItem(stringResource(R.string.tab_library), SpotiIcons.Library),
                    ),
                    selected = tab,
                    onSelect = {
                        tab = it
                        showGallery = false
                    },
                )
            }
        }
    }

    @Composable
    private fun SongsScreen(tracks: List<Track>?, currentTrackId: Long?, onOpenGallery: () -> Unit) {
        val scanning by scanner.progress.collectAsStateWithLifecycle()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 160.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.app_name),
                        style = SpotiTheme.type.headline,
                        color = SpotiTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (scanning != null) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp)
                    } else {
                        SpotiIconButton(SpotiIcons.Refresh, stringResource(R.string.rescan), { scanner.requestScan() })
                    }
                    SpotiIconButton(SpotiIcons.Settings, stringResource(R.string.component_gallery), onOpenGallery)
                }
            }
            when {
                tracks == null -> items(8) { TrackRowPlaceholder() }
                tracks.isEmpty() -> item {
                    Text(
                        stringResource(if (scanning != null) R.string.scanning else R.string.no_tracks),
                        style = SpotiTheme.type.body,
                        color = SpotiTheme.colors.textSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                else -> itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        title = track.title,
                        subtitle = track.artist,
                        coverModel = track.coverArtUri,
                        isCurrent = track.id == currentTrackId,
                        onClick = { playback.playTracks(tracks, index) },
                    )
                }
            }
        }
    }

    @Composable
    private fun Placeholder() {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.coming_soon), style = SpotiTheme.type.body, color = SpotiTheme.colors.textSecondary)
        }
    }
}
