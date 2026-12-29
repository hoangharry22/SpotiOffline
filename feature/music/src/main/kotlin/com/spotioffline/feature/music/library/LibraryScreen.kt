package com.spotioffline.feature.music.library

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.spotioffline.core.model.BuiltInList
import com.spotioffline.core.model.builtInList
import com.spotioffline.feature.music.common.aboveMiniPlayer
import com.spotioffline.core.ui.component.BackToTopButton
import com.spotioffline.core.ui.component.rememberShowsBackToTop
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.coverOf
import com.spotioffline.core.ui.component.CoverShape
import com.spotioffline.core.ui.component.FilterChipRow
import com.spotioffline.core.ui.component.MediaCard
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.component.TrackRowPlaceholder
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.LocalMusicActions
import com.spotioffline.feature.music.common.albumsCount
import com.spotioffline.feature.music.common.itemsOrNull
import com.spotioffline.feature.music.common.playlistTitle
import com.spotioffline.feature.music.common.songsCount
import com.spotioffline.feature.music.navigation.Route

enum class LibraryFilter(val label: Int) {
    Playlists(R.string.filter_playlists),
    Albums(R.string.filter_albums),
    Artists(R.string.filter_artists),
    Songs(R.string.filter_songs),
    Genres(R.string.filter_genres),
    Folders(R.string.filter_folders),
}

/** One row or tile of the library, whatever kind of collection it is. */
private data class Entry(val key: String, val title: String, val subtitle: String, val cover: Any?, val circular: Boolean, val route: Route)

@Composable
fun LibraryScreen(vm: MusicViewModel, onOpen: (Route) -> Unit, padding: PaddingValues) {
    // Held by the view model: this screen leaves composition while a collection is open, and must come back
    // on the tab it was showing.
    var filter by vm.libraryFilter
    var grid by vm.libraryGrid
    val scanning by vm.scanner.progress.collectAsStateWithLifecycle()
    val state by vm.playbackStill.collectAsStateWithLifecycle()
    val actions = LocalMusicActions.current
    val gridState = vm.libraryScrollState(
        if (filter == LibraryFilter.Songs) "songs" else "${filter.name}-${if (grid) "grid" else "list"}",
    )
    val showsBackToTop = rememberShowsBackToTop(gridState)
    val scope = rememberCoroutineScope()
    val rescan = com.spotioffline.feature.music.common.rememberRescan(vm)
    // The folder whose exclusion waits on the user's yes, after a long press on it.
    var excluding by remember { mutableStateOf<Entry?>(null) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_library), style = SpotiTheme.type.headline, color = SpotiTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            if (scanning != null) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp)
            } else {
                SpotiIconButton(SpotiIcons.Refresh, stringResource(R.string.rescan), rescan)
            }
            SpotiIconButton(if (grid) SpotiIcons.ListView else SpotiIcons.Grid, stringResource(R.string.toggle_layout), { grid = !grid })
            // At the end of the bar, where Home keeps it too.
            SpotiIconButton(SpotiIcons.Settings, stringResource(R.string.settings), { onOpen(Route.Settings) })
        }
        FilterChipRow(
            options = LibraryFilter.entries,
            selected = filter,
            label = { stringResource(it.label) },
            onSelect = { it?.let { selected -> filter = selected } },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            scrollState = vm.libraryChipScroll,
        )

        if (filter == LibraryFilter.Songs) {
            val tracks = vm.library.tracks.collectAsStateWithLifecycle().value.itemsOrNull
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), state = gridState, contentPadding = padding) {
                if (tracks == null) {
                    items(8) { TrackRowPlaceholder() }
                } else {
                    items(tracks.size, key = { tracks[it].id }) { index ->
                        val track = tracks[index]
                        TrackRow(track.title, track.artist, { vm.play(tracks, index) }, coverModel = track.coverArtUri, isCurrent = track.id == state.currentTrackId, onMore = { actions.openTrackOptions(track) })
                    }
                }
            }
        }

        val entries = if (filter == LibraryFilter.Songs) null else entriesFor(vm, filter)
        if (filter == LibraryFilter.Songs) {
            // Listed above.
        } else if (grid) {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp),
                Modifier.fillMaxSize(),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding()),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(entries.orEmpty(), key = { it.key }) { e ->
                    MediaCard(e.title, e.subtitle, e.cover, { onOpen(e.route) }, width = null, circular = e.circular, onLongClick = (e.route as? Route.Folder)?.let { { excluding = e } })
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), state = gridState, contentPadding = padding) {
                if (entries == null) {
                    items(8) { TrackRowPlaceholder() }
                } else {
                    items(entries, key = { it.key }, span = { GridItemSpan(1) }) { e -> EntryRow(e, onLongClick = (e.route as? Route.Folder)?.let { { excluding = e } }) { onOpen(e.route) } }
                }
            }
        }
    }
    // The tab's own action, floating in the corner above the mini player.
    val songs = if (filter == LibraryFilter.Songs) vm.library.tracks.collectAsStateWithLifecycle().value.itemsOrNull else null
    val action: Pair<Int, () -> Unit>? = when (filter) {
        LibraryFilter.Playlists -> R.string.create_playlist to { actions.newPlaylist = emptyList() }
        LibraryFilter.Songs -> songs?.takeIf { it.isNotEmpty() }?.let { R.string.shuffle_all to { vm.shuffle(it) } }
        else -> null
    }
    if (action != null) {
        FloatingAction(
            icon = if (filter == LibraryFilter.Playlists) SpotiIcons.Add else SpotiIcons.Shuffle,
            label = stringResource(action.first),
            onClick = action.second,
            modifier = Modifier.align(Alignment.BottomEnd).aboveMiniPlayer().padding(end = 16.dp),
        )
    }
    excluding?.let { folder ->
        com.spotioffline.core.ui.component.ConfirmDialog(
            title = stringResource(R.string.exclude_folder_title),
            message = stringResource(R.string.exclude_folder_message, folder.title),
            confirm = stringResource(R.string.exclude_folder),
            cancel = stringResource(R.string.cancel),
            onConfirm = { (folder.route as? Route.Folder)?.let { vm.excludeFolder(it.path) } },
            onDismiss = { excluding = null },
        )
    }
    BackToTopButton(
        showsBackToTop,
        stringResource(R.string.back_to_top),
        { scope.launch { gridState.animateScrollToItem(0) } },
        // Above the floating action, where there is one.
        Modifier.align(Alignment.BottomCenter).aboveMiniPlayer().padding(bottom = if (action != null) 60.dp else 0.dp),
    )
    }
}

@Composable
private fun entriesFor(vm: MusicViewModel, filter: LibraryFilter): List<Entry>? = when (filter) {
    LibraryFilter.Playlists -> vm.library.playlists.collectAsStateWithLifecycle().value.itemsOrNull?.let { list ->
        val recent by remember { vm.collectionTracks("recent") { vm.library.recentlyPlayedTracks() } }.collectAsStateWithLifecycle()
        val top by remember { vm.collectionTracks("top") { vm.library.mostPlayedTracks() } }.collectAsStateWithLifecycle()
        fun historyCover(tracks: List<com.spotioffline.core.model.Track>?) =
            coverOf(tracks.orEmpty().mapNotNull { it.coverArtUri }.distinct())
        val history = listOf(
            Entry("recent", stringResource(R.string.recently_played), stringResource(R.string.playlist), historyCover(recent.itemsOrNull), false, Route.RecentlyPlayed),
            Entry("top", stringResource(R.string.most_played), stringResource(R.string.playlist), historyCover(top.itemsOrNull), false, Route.MostPlayed),
        )
        list.filter { it.builtInList != BuiltInList.FAVORITES }.map { p ->
            Entry("p${p.id}", playlistTitle(p), "${stringResource(R.string.playlist)} • ${songsCount(p.trackCount)}", coverOf(p.coverArtUris), false, Route.Playlist(p.id))
        } + history
    }
    LibraryFilter.Albums -> vm.library.albums.collectAsStateWithLifecycle().value.itemsOrNull?.map { a ->
        Entry("a${a.id}", a.title, "${stringResource(R.string.album)} • ${a.artistName}", a.coverArtUri, false, Route.Album(a.id))
    }
    LibraryFilter.Artists -> vm.library.listedArtists.collectAsStateWithLifecycle().value.itemsOrNull?.map { a ->
        Entry("r${a.id}", a.name, "${songsCount(a.trackCount)} • ${albumsCount(a.albumCount)}", a.coverArtUris.firstOrNull(), true, Route.Artist(a.id))
    }
    LibraryFilter.Genres -> vm.library.genres.collectAsStateWithLifecycle().value.itemsOrNull?.map { g ->
        Entry("g${g.id}", g.name, songsCount(g.trackCount), g.coverArtUris.firstOrNull(), false, Route.Genre(g.id))
    }
    LibraryFilter.Folders -> vm.library.folders.collectAsStateWithLifecycle().value.itemsOrNull?.map { f ->
        Entry("f${f.path}", f.name, songsCount(f.trackCount), coverOf(f.coverArtUris), false, Route.Folder(f.path))
    }
    LibraryFilter.Songs -> emptyList()
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun EntryRow(entry: Entry, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImage(entry.cover, Modifier.size(64.dp), shape = if (entry.circular) CoverShape.Circle else CoverShape.Rounded)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.subtitle, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A tab's main action: a green pill with [icon] and [label], floating in a corner. */
@Composable
private fun FloatingAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .shadow(6.dp, androidx.compose.foundation.shape.RoundedCornerShape(50))
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(SpotiTheme.colors.accent)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(22.dp), tint = SpotiTheme.colors.onAccent)
        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
        Text(label, style = SpotiTheme.type.label, color = SpotiTheme.colors.onAccent)
    }
}
