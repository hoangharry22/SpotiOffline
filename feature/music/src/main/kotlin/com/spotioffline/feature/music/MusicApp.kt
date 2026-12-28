package com.spotioffline.feature.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.ui.component.BottomNav
import com.spotioffline.core.ui.component.BottomNavItem
import com.spotioffline.core.ui.component.MiniPlayer
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.feature.music.common.LocalMusicActions
import com.spotioffline.feature.music.common.MusicActions
import com.spotioffline.feature.music.common.MusicActionsHost
import com.spotioffline.feature.music.common.StatusBarScrim
import com.spotioffline.feature.music.detail.AlbumScreen
import com.spotioffline.feature.music.detail.ArtistScreen
import com.spotioffline.feature.music.detail.FolderScreen
import com.spotioffline.feature.music.detail.GenreScreen
import com.spotioffline.feature.music.detail.HistoryScreen
import com.spotioffline.feature.music.detail.PlaylistScreen
import com.spotioffline.feature.music.home.HomeScreen
import com.spotioffline.feature.music.mix.MixScreen
import com.spotioffline.feature.music.settings.EqualizerScreen
import com.spotioffline.feature.music.settings.SettingsScreen
import com.spotioffline.feature.music.library.LibraryScreen
import com.spotioffline.feature.music.navigation.Route
import com.spotioffline.feature.music.navigation.Tab
import com.spotioffline.feature.music.player.LyricsScreen
import com.spotioffline.feature.music.player.NowPlayingScreen
import com.spotioffline.feature.music.player.QueueScreen
import com.spotioffline.feature.music.search.SearchScreen

/** Room left at the bottom of every list for the mini player and the tab bar floating over it. */
private val ListBottomPadding = PaddingValues(bottom = 170.dp)

/**
 * The whole music UI: three tabs, each with its own back stack, the mini player and tab bar floating at
 * the bottom, and the full player and queue sliding up over everything.
 */
@Composable
fun MusicApp(vm: MusicViewModel = hiltViewModel()) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val stacks = remember { Tab.entries.associateWith { mutableStateListOf(it.root) } }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    val stack: SnapshotStateList<Route> = stacks.getValue(tab)

    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val tracksById by vm.library.tracksById.collectAsStateWithLifecycle()
    val favorites by vm.library.favoriteTrackIds.collectAsStateWithLifecycle()
    val current = state.currentTrackId?.let(tracksById::get)

    fun open(route: Route) { stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val actions = remember {
        MusicActions(navigate = { route ->
            // Opened from the player or queue: close them so the screen shows.
            queueOpen = false
            lyricsOpen = false
            playerOpen = false
            stacks.getValue(tab).add(route)
        })
    }

    BackHandler(enabled = !playerOpen && (stack.size > 1 || tab != Tab.Home)) {
        if (stack.size > 1) back() else tab = Tab.Home
    }
    BackHandler(enabled = playerOpen && !queueOpen && !lyricsOpen) { playerOpen = false }
    BackHandler(enabled = lyricsOpen) { lyricsOpen = false }
    BackHandler(enabled = queueOpen) { queueOpen = false }

    CompositionLocalProvider(LocalMusicActions provides actions) {
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab to stack.last(),
            transitionSpec = {
                if (initialState.first != targetState.first) {
                    fadeIn() togetherWith fadeOut()
                } else if (stack.contains(initialState.second)) {
                    slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut()
                } else {
                    fadeIn() togetherWith slideOutHorizontally { it / 3 } + fadeOut()
                }
            },
            label = "screen",
        ) { (_, route) ->
            Screen(vm, route, ::open, ::back)
        }
        // Tab roots scroll under the status bar; detail screens draw their own coloured header there.
        if (stack.size == 1) StatusBarScrim(Modifier.align(Alignment.TopCenter))

        Column(Modifier.align(Alignment.BottomCenter)) {
            if (current != null) {
                MiniPlayer(
                    title = current.title,
                    artist = current.artist,
                    coverModel = current.coverArtUri,
                    isPlaying = state.isPlaying,
                    progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f,
                    onClick = { playerOpen = true },
                    onPlayPause = { vm.playback.togglePlayPause() },
                    isFavorite = current.id in favorites,
                    onToggleFavorite = { vm.toggleFavorite(current.id) },
                    playLabel = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                )
            }
            BottomNav(
                items = listOf(
                    BottomNavItem(stringResource(R.string.tab_home), SpotiIcons.HomeOutline, SpotiIcons.Home),
                    BottomNavItem(stringResource(R.string.tab_search), SpotiIcons.Search),
                    BottomNavItem(stringResource(R.string.tab_library), SpotiIcons.Library),
                ),
                selected = tab.ordinal,
                onSelect = { index ->
                    val picked = Tab.entries[index]
                    // Tapping the open tab again returns it to its first screen.
                    if (picked == tab) stacks.getValue(picked).let { s -> while (s.size > 1) s.removeAt(s.lastIndex) }
                    tab = picked
                },
            )
        }

        AnimatedVisibility(
            visible = playerOpen && current != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            NowPlayingScreen(vm, onClose = { playerOpen = false }, onOpenQueue = { queueOpen = true }, onOpenLyrics = { lyricsOpen = true })
        }
        AnimatedVisibility(visible = queueOpen && playerOpen, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            QueueScreen(vm, onClose = { queueOpen = false })
        }
        AnimatedVisibility(visible = lyricsOpen && playerOpen && current != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            current?.let { LyricsScreen(vm, it, onClose = { lyricsOpen = false }) }
        }
        MusicActionsHost(vm, actions)
    }
    }
}

@Composable
private fun Screen(vm: MusicViewModel, route: Route, open: (Route) -> Unit, back: () -> Unit) {
    val p = ListBottomPadding
    when (route) {
        Route.Home -> HomeScreen(vm, open, p)
        Route.Search -> SearchScreen(vm, open, p)
        Route.Library -> LibraryScreen(vm, open, p)
        is Route.Album -> AlbumScreen(vm, route.id, back, p)
        is Route.Artist -> ArtistScreen(vm, route.id, back, open, p)
        is Route.Playlist -> PlaylistScreen(vm, route.id, back, p)
        is Route.Genre -> GenreScreen(vm, route.id, back, p)
        is Route.Folder -> FolderScreen(vm, route.path, back, p)
        Route.RecentlyPlayed -> HistoryScreen(vm, mostPlayed = false, back, p)
        Route.MostPlayed -> HistoryScreen(vm, mostPlayed = true, back, p)
        is Route.Mix -> MixScreen(vm, route.index, back, p)
        Route.Settings -> SettingsScreen(vm, back, { open(Route.Equalizer) }, p)
        Route.Equalizer -> EqualizerScreen(back, p)
    }
}
