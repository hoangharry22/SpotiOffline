package com.spotioffline.feature.music.detail

import com.spotioffline.core.ui.component.coverOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.ui.component.MediaCard
import com.spotioffline.core.ui.component.SectionHeader
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.LocalMusicActions
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.feature.music.common.albumsCount
import com.spotioffline.feature.music.common.itemsOrNull
import com.spotioffline.feature.music.common.playlistTitle
import com.spotioffline.feature.music.common.songsCount
import com.spotioffline.feature.music.navigation.Route
import kotlinx.coroutines.flow.map

@Composable
fun AlbumScreen(vm: MusicViewModel, id: Long, onBack: () -> Unit, padding: PaddingValues) {
    val album by remember(id) { vm.library.album(id) }.collectAsStateWithLifecycle(vm.library.albums.value.itemsOrNull?.firstOrNull { it.id == id })
    val tracks by remember(id) { vm.collectionTracks("album$id") { vm.library.albumTracks(id) } }.collectAsStateWithLifecycle()
    val a = album
    val list = tracks.itemsOrNull
    CollectionScreen(
        vm = vm,
        title = a?.title.orEmpty(),
        subtitle = listOfNotNull(a?.artistName, a?.year?.toString(), list?.let { songsCount(it.size) }).joinToString(" • "),
        coverModel = a?.coverArtUri,
        tracks = list,
        parent = PlaybackParent.Album(id),
        onBack = onBack,
        bottomPadding = padding,
        numbered = true,
    )
}

@Composable
fun ArtistScreen(vm: MusicViewModel, id: Long, onBack: () -> Unit, onOpen: (Route) -> Unit, padding: PaddingValues) {
    val artist by remember(id) { vm.library.artist(id) }.collectAsStateWithLifecycle(vm.library.listedArtists.value.itemsOrNull?.firstOrNull { it.id == id })
    val tracks by remember(id) { vm.collectionTracks("artist$id") { vm.library.artistTracks(id) } }.collectAsStateWithLifecycle()
    val albums by remember(id) {
        vm.library.albums.map { content -> content.itemsOrNull?.filter { id in it.artistIds }?.sortedByDescending { it.year ?: 0 }.orEmpty() }
    }.collectAsStateWithLifecycle(emptyList())
    val a = artist
    CollectionScreen(
        vm = vm,
        title = a?.name.orEmpty(),
        subtitle = listOfNotNull(a?.let { songsCount(it.trackCount) }, a?.let { albumsCount(it.albumCount) }).joinToString(" • "),
        coverModel = a?.coverArtUris?.firstOrNull(),
        tracks = tracks.itemsOrNull,
        parent = PlaybackParent.Artist(id),
        onBack = onBack,
        bottomPadding = padding,
        circularCover = true,
        extra = {
            if (albums.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.albums_heading)) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(albums, key = { it.id }) { album ->
                            MediaCard(album.title, album.year?.toString(), album.coverArtUri, { onOpen(Route.Album(album.id)) })
                        }
                    }
                }
            }
        },
    )
}

@Composable
fun PlaylistScreen(vm: MusicViewModel, id: Long, onBack: () -> Unit, padding: PaddingValues) {
    val playlists by vm.library.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.itemsOrNull?.firstOrNull { it.id == id }
    val tracks by remember(id) { vm.collectionTracks("playlist$id") { vm.library.playlistTracks(id) } }.collectAsStateWithLifecycle()
    val list = tracks.itemsOrNull
    // Deleted while open: leave the screen.
    LaunchedEffect(playlists, playlist) { if (playlists is LibraryContent.Ready && playlist == null) onBack() }
    CollectionScreen(
        vm = vm,
        title = playlist?.let { playlistTitle(it) }.orEmpty(),
        subtitle = listOfNotNull(stringResource(R.string.playlist), list?.let { songsCount(it.size) }).joinToString(" • "),
        coverModel = playlist?.coverArtUris?.takeIf { it.isNotEmpty() }?.let(::coverOf) ?: list?.firstOrNull()?.coverArtUri,
        tracks = list,
        parent = PlaybackParent.Playlist(id),
        onBack = onBack,
        bottomPadding = padding,
        playlistId = id,
        headerActions = {
            if (playlist != null && !playlist.isBuiltIn) {
                val actions = LocalMusicActions.current
                // Right after Shuffle: songs to add, picked from the whole library.
                SpotiIconButton(SpotiIcons.Add, stringResource(R.string.add_songs), { actions.addingSongsTo = playlist })
                SpotiIconButton(SpotiIcons.Edit, stringResource(R.string.rename_playlist), { actions.renaming = playlist })
                SpotiIconButton(SpotiIcons.Delete, stringResource(R.string.delete_playlist), {
                    actions.deleting = playlist
                })
            }
        },
    )
}

@Composable
fun GenreScreen(vm: MusicViewModel, id: Long, onBack: () -> Unit, padding: PaddingValues) {
    val genre by remember(id) { vm.library.genre(id) }.collectAsStateWithLifecycle(vm.library.genres.value.itemsOrNull?.firstOrNull { it.id == id })
    val tracks by remember(id) { vm.collectionTracks("genre$id") { vm.library.genreTracks(id) } }.collectAsStateWithLifecycle()
    val list = tracks.itemsOrNull
    CollectionScreen(
        vm = vm,
        title = genre?.name.orEmpty(),
        subtitle = listOfNotNull(stringResource(R.string.genre), list?.let { songsCount(it.size) }).joinToString(" • "),
        coverModel = genre?.coverArtUris?.firstOrNull(),
        tracks = list,
        parent = PlaybackParent.Genre(id),
        onBack = onBack,
        bottomPadding = padding,
    )
}

@Composable
fun FolderScreen(vm: MusicViewModel, path: String, onBack: () -> Unit, padding: PaddingValues) {
    val tracks by remember(path) { vm.collectionTracks("folder$path") { vm.library.folderTracks(path, isVideo = false) } }.collectAsStateWithLifecycle()
    val list = tracks.itemsOrNull
    val folders by vm.library.folders.collectAsStateWithLifecycle()
    val folder = folders.itemsOrNull?.firstOrNull { it.path == path }
    CollectionScreen(
        vm = vm,
        title = path.trimEnd('/').substringAfterLast('/'),
        subtitle = listOfNotNull(stringResource(R.string.folder), list?.let { songsCount(it.size) }).joinToString(" • "),
        coverModel = folder?.coverArtUris?.takeIf { it.isNotEmpty() }?.let(::coverOf) ?: list?.firstOrNull()?.coverArtUri,
        tracks = list,
        parent = PlaybackParent.Folder(path, isVideo = false),
        onBack = onBack,
        bottomPadding = padding,
    )
}

@Composable
fun HistoryScreen(vm: MusicViewModel, mostPlayed: Boolean, onBack: () -> Unit, padding: PaddingValues) {
    val tracks by remember(mostPlayed) {
        if (mostPlayed) vm.collectionTracks("top") { vm.library.mostPlayedTracks() }
        else vm.collectionTracks("recent") { vm.library.recentlyPlayedTracks() }
    }.collectAsStateWithLifecycle()
    val list = tracks.itemsOrNull
    CollectionScreen(
        vm = vm,
        title = stringResource(if (mostPlayed) R.string.most_played else R.string.recently_played),
        subtitle = list?.let { songsCount(it.size) }.orEmpty(),
        coverModel = coverOf(list.orEmpty().mapNotNull { it.coverArtUri }.distinct()),
        tracks = list,
        parent = if (mostPlayed) PlaybackParent.MostPlayed else PlaybackParent.RecentlyPlayed,
        onBack = onBack,
        bottomPadding = padding,
    )
}
