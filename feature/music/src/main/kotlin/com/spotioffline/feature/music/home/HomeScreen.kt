package com.spotioffline.feature.music.home

import com.spotioffline.core.model.BuiltInList
import com.spotioffline.core.model.builtInList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.ui.component.MediaCard
import com.spotioffline.core.ui.component.Shelf
import com.spotioffline.core.ui.component.ShortcutTile
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.itemsOrNull
import com.spotioffline.feature.music.common.playlistTitle
import com.spotioffline.feature.music.mix.MixCard
import com.spotioffline.feature.music.navigation.Route
import java.time.LocalTime

private data class Shortcut(val key: String, val title: String, val cover: Any?, val route: Route)

/**
 * Greeting, a grid of six quick shortcuts, then shelves built from the library and listening history.
 * Phase 4 replaces the plain shelves with generated mixes.
 */
@Composable
fun HomeScreen(vm: MusicViewModel, onOpen: (Route) -> Unit, padding: PaddingValues) {
    val playlists by vm.library.playlists.collectAsStateWithLifecycle()
    val albums by vm.library.albums.collectAsStateWithLifecycle()
    val artists by vm.library.listedArtists.collectAsStateWithLifecycle()
    val genres by vm.library.genres.collectAsStateWithLifecycle()
    val recent by remember { vm.library.recentlyPlayedTracks() }.collectAsStateWithLifecycle(LibraryContent.Loading)
    val top by remember { vm.library.mostPlayedTracks() }.collectAsStateWithLifecycle(LibraryContent.Loading)

    val mixes by vm.mixes.collectAsStateWithLifecycle()
    val recentTracks = recent.itemsOrNull.orEmpty()
    val topTracks = top.itemsOrNull.orEmpty()
    val allAlbums = albums.itemsOrNull.orEmpty()
    val byId = remember(allAlbums) { allAlbums.associateBy { it.id } }

    val shortcuts = buildList {
        playlists.itemsOrNull?.firstOrNull { it.builtInList != BuiltInList.FAVORITES }?.let { add(Shortcut("p${it.id}", playlistTitle(it), it.coverArtUris.firstOrNull(), Route.Playlist(it.id))) }
        if (topTracks.isNotEmpty()) add(Shortcut("top", stringResource(R.string.most_played), topTracks.first().coverArtUri, Route.MostPlayed))
        recentTracks.map { it.albumId }.distinct().mapNotNull(byId::get).forEach { add(Shortcut("a${it.id}", it.title, it.coverArtUri, Route.Album(it.id))) }
        allAlbums.sortedByDescending { it.dateAddedSeconds }.forEach { add(Shortcut("a${it.id}", it.title, it.coverArtUri, Route.Album(it.id))) }
    }.distinctBy { it.key }.take(6)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Row(
                Modifier.statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(com.spotioffline.core.ui.R.drawable.app_logo),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(32.dp),
                )
                Text(
                    stringResource(greeting()),
                    style = SpotiTheme.type.headline,
                    color = SpotiTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                SpotiIconButton(SpotiIcons.Settings, stringResource(R.string.settings), { onOpen(Route.Settings) })
            }
        }
        if (shortcuts.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shortcuts.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { ShortcutTile(it.title, it.cover, { onOpen(it.route) }, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else if (albums is LibraryContent.Ready) {
            item {
                Text(
                    stringResource(R.string.empty_library),
                    style = SpotiTheme.type.body,
                    color = SpotiTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        if (mixes.isNotEmpty()) {
            item {
                Shelf(stringResource(R.string.shelf_mixes)) {
                    items(mixes, key = { "m${it.index}" }) { mix -> MixCard(mix, { onOpen(Route.Mix(mix.index)) }) }
                }
            }
        }
        if (recentTracks.isNotEmpty()) {
            item {
                Shelf(stringResource(R.string.shelf_recently_played)) {
                    items(recentTracks.take(15), key = { "r${it.id}" }) { t ->
                        MediaCard(t.title, t.artist, t.coverArtUri, { vm.play(recentTracks, recentTracks.indexOf(t), PlaybackParent.RecentlyPlayed) })
                    }
                }
            }
        }
        if (topTracks.isNotEmpty()) {
            item {
                Shelf(stringResource(R.string.shelf_most_played)) {
                    items(topTracks.take(15), key = { "t${it.id}" }) { t ->
                        MediaCard(t.title, t.artist, t.coverArtUri, { vm.play(topTracks, topTracks.indexOf(t), PlaybackParent.MostPlayed) })
                    }
                }
            }
        }
        if (allAlbums.isNotEmpty()) {
            item {
                Shelf(stringResource(R.string.shelf_recently_added)) {
                    items(allAlbums.sortedByDescending { it.dateAddedSeconds }.take(15), key = { "n${it.id}" }) { a ->
                        MediaCard(a.title, a.artistName, a.coverArtUri, { onOpen(Route.Album(a.id)) })
                    }
                }
            }
        }
        artists.itemsOrNull?.takeIf { it.isNotEmpty() }?.let { list ->
            item {
                Shelf(stringResource(R.string.shelf_artists)) {
                    items(list.sortedByDescending { it.trackCount }.take(15), key = { "ar${it.id}" }) { a ->
                        MediaCard(a.name, stringResource(R.string.artist), a.coverArtUris.firstOrNull(), { onOpen(Route.Artist(a.id)) }, width = 120.dp, circular = true)
                    }
                }
            }
        }
        genres.itemsOrNull?.takeIf { it.isNotEmpty() }?.let { list ->
            item {
                Shelf(stringResource(R.string.shelf_genres)) {
                    items(list.sortedByDescending { it.trackCount }.take(15), key = { "g${it.id}" }) { g ->
                        MediaCard(g.name, null, g.coverArtUris.firstOrNull(), { onOpen(Route.Genre(g.id)) })
                    }
                }
            }
        }
    }
}

private fun greeting(): Int = when (LocalTime.now().hour) {
    in 5..11 -> R.string.greeting_morning
    in 12..17 -> R.string.greeting_afternoon
    else -> R.string.greeting_evening
}
