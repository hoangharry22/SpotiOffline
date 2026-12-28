package com.spotioffline.feature.music.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.model.BuiltInList
import com.spotioffline.core.model.Playlist
import com.spotioffline.core.model.builtInList
import com.spotioffline.feature.music.R

/** m:ss, or h:mm:ss for an hour or more. */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun songsCount(count: Int): String = pluralStringResource(R.plurals.songs_count, count, count)

@Composable
fun albumsCount(count: Int): String = pluralStringResource(R.plurals.albums_count, count, count)

/** A playlist's shown name: the built-in ones are named by the app, in the user's language. */
@Composable
fun playlistTitle(playlist: Playlist): String = when (playlist.builtInList) {
    BuiltInList.FAVORITES -> stringResource(R.string.favorites)
    BuiltInList.RECENTLY_PLAYED -> stringResource(R.string.recently_played)
    BuiltInList.MOST_PLAYED -> stringResource(R.string.most_played)
    null -> playlist.name
}

val <T> LibraryContent<T>.itemsOrNull: List<T>? get() = (this as? LibraryContent.Ready)?.items
