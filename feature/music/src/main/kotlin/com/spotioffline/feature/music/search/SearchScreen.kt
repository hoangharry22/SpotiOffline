package com.spotioffline.feature.music.search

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.data.search.SearchIndex
import com.spotioffline.core.ui.component.CategoryTile
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.CoverShape
import com.spotioffline.core.ui.component.SectionHeader
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.LocalMusicActions
import com.spotioffline.feature.music.common.itemsOrNull
import com.spotioffline.feature.music.common.playlistTitle
import com.spotioffline.feature.music.navigation.Route

private const val RESULTS_PER_KIND = 5

/** A search box over genre tiles; typing shows instant results grouped by songs, artists, albums and playlists. */
@Composable
fun SearchScreen(vm: MusicViewModel, onOpen: (Route) -> Unit, padding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    val tracks = vm.library.tracks.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val artists = vm.library.listedArtists.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val albums = vm.library.albums.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val playlists = vm.library.playlists.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val genres = vm.library.genres.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val state by vm.playback.playbackState.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val actions = LocalMusicActions.current

    val trackIndex = remember(tracks) { SearchIndex(tracks) { listOf(it.title, it.artist, it.album) } }
    val artistIndex = remember(artists) { SearchIndex(artists) { listOf(it.name) } }
    val albumIndex = remember(albums) { SearchIndex(albums) { listOf(it.title, it.artistName) } }
    val playlistIndex = remember(playlists) { SearchIndex(playlists) { listOf(it.name) } }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.tab_search),
            style = SpotiTheme.type.headline,
            color = SpotiTheme.colors.textPrimary,
            modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 16.dp, bottom = 12.dp),
        )
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.size(8.dp))

        if (query.isBlank()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item { SectionHeader(stringResource(R.string.browse_all)) }
                items(genres.sortedByDescending { it.trackCount }.chunked(2)) { pair ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { g -> CategoryTile(g.name, g.coverArtUris.firstOrNull(), { onOpen(Route.Genre(g.id)) }, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            return@Column
        }

        val foundTracks = trackIndex.search(query).let { it.items.take(it.foundByTextCount) }
        val foundArtists = artistIndex.search(query).let { it.items.take(it.foundByTextCount) }.take(RESULTS_PER_KIND)
        val foundAlbums = albumIndex.search(query).let { it.items.take(it.foundByTextCount) }.take(RESULTS_PER_KIND)
        val foundPlaylists = playlistIndex.search(query).let { it.items.take(it.foundByTextCount) }.take(RESULTS_PER_KIND)

        LazyColumn(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { focus.clearFocus() }, contentPadding = padding) {
            if (foundTracks.isEmpty() && foundArtists.isEmpty() && foundAlbums.isEmpty() && foundPlaylists.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_no_results, query),
                        style = SpotiTheme.type.body,
                        color = SpotiTheme.colors.textSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            if (foundTracks.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_songs)) }
                items(foundTracks.take(RESULTS_PER_KIND * 2), key = { "t${it.id}" }) { t ->
                    TrackRow(t.title, t.artist, {
                        focus.clearFocus()
                        vm.play(foundTracks, foundTracks.indexOf(t))
                    }, coverModel = t.coverArtUri, isCurrent = t.id == state.currentTrackId, onMore = { actions.openTrackOptions(t) })
                }
            }
            if (foundArtists.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_artists)) }
                items(foundArtists, key = { "r${it.id}" }) { a ->
                    ResultRow(a.name, stringResource(R.string.artist), a.coverArtUris.firstOrNull(), circular = true) { onOpen(Route.Artist(a.id)) }
                }
            }
            if (foundAlbums.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_albums)) }
                items(foundAlbums, key = { "a${it.id}" }) { a ->
                    ResultRow(a.title, "${stringResource(R.string.album)} • ${a.artistName}", a.coverArtUri) { onOpen(Route.Album(a.id)) }
                }
            }
            if (foundPlaylists.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_playlists)) }
                items(foundPlaylists, key = { "p${it.id}" }) { p ->
                    ResultRow(playlistTitle(p), stringResource(R.string.playlist), p.coverArtUris.firstOrNull()) { onOpen(Route.Playlist(p.id)) }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SpotiIcons.Search, null, tint = Color.Black, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.search_hint), style = SpotiTheme.type.body, color = Color(0xFF535353), maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = SpotiTheme.type.body.copy(color = Color.Black),
                cursorBrush = SolidColor(Color.Black),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            SpotiIconButton(SpotiIcons.Close, stringResource(R.string.clear), { onChange("") }, tint = Color.Black)
        }
    }
}

@Composable
private fun ResultRow(title: String, subtitle: String, cover: Any?, circular: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImage(cover, Modifier.size(48.dp), shape = if (circular) CoverShape.Circle else CoverShape.Rounded)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
