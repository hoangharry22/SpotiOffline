package com.spotioffline.feature.music.common

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.model.Playlist
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import java.text.Normalizer

/**
 * Picks songs to add to [playlist]: every song in the library, found by title, artist or album as typed - accents
 * ignored, so "lac troi" finds "Lạc Trôi" - and ticked one by one. Songs already in it are shown, dimmed and not offered.
 */
@Composable
fun AddSongsScreen(vm: MusicViewModel, playlist: Playlist, onClose: () -> Unit) {
    val context = LocalContext.current
    val all = vm.library.tracks.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    val inPlaylist by remember(playlist.id) { vm.collectionTracks("playlist${playlist.id}") { vm.library.playlistTracks(playlist.id) } }
        .collectAsStateWithLifecycle()
    val already = remember(inPlaylist) { inPlaylist.itemsOrNull.orEmpty().mapTo(HashSet()) { it.id } }
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<Long>() }
    val shown = remember(all, query) {
        val words = folded(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) all else all.filter { t -> folded("${t.title} ${t.artist} ${t.album}").let { text -> words.all { it in text } } }
    }
    BackHandler(onBack = onClose)
    val added = stringResource(R.string.added_to_playlist, playlistTitle(playlist))

    Column(Modifier.fillMaxSize().background(SpotiTheme.colors.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotiIconButton(SpotiIcons.Back, stringResource(R.string.close), onClose)
            Text(
                stringResource(R.string.add_songs_to, playlistTitle(playlist)),
                style = SpotiTheme.type.itemTitle,
                color = SpotiTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(8.dp))
                .background(SpotiTheme.colors.surfaceHighlight).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SpotiIcons.Search, null, Modifier.size(20.dp), tint = SpotiTheme.colors.textSecondary)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(stringResource(R.string.add_songs_search), style = SpotiTheme.type.body, color = SpotiTheme.colors.textMuted)
                BasicTextField(
                    query,
                    { query = it },
                    singleLine = true,
                    textStyle = SpotiTheme.type.body.copy(color = SpotiTheme.colors.textPrimary),
                    cursorBrush = SolidColor(SpotiTheme.colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                items(shown, key = { it.id }) { track ->
                    val isIn = track.id in already
                    val isPicked = track.id in picked
                    Row(
                        Modifier.fillMaxWidth().alpha(if (isIn) 0.45f else 1f)
                            .clickable(enabled = !isIn) { if (isPicked) picked.remove(track.id) else picked.add(track.id) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(track.coverArtUri, Modifier.size(48.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(track.title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (isIn) stringResource(R.string.add_songs_already) else track.artist,
                                style = SpotiTheme.type.caption,
                                color = SpotiTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // A tick in a circle: filled green once picked, or for a song already there.
                        val filled = isPicked || isIn
                        Box(
                            Modifier.size(24.dp).clip(CircleShape)
                                .then(if (filled) Modifier.background(SpotiTheme.colors.accent) else Modifier.border(2.dp, SpotiTheme.colors.textSecondary, CircleShape)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (filled) Icon(SpotiIcons.Check, null, Modifier.size(16.dp), tint = SpotiTheme.colors.onAccent)
                        }
                    }
                }
            }
            if (picked.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp).clip(RoundedCornerShape(50)).background(SpotiTheme.colors.accent)
                        .clickable {
                            val ids = picked.toSet()
                            vm.addToPlaylist(playlist.id, all.filter { it.id in ids })
                            Toast.makeText(context, added, Toast.LENGTH_SHORT).show()
                            onClose()
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(SpotiIcons.Add, null, Modifier.size(20.dp), tint = SpotiTheme.colors.onAccent)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_songs_count, picked.size), style = SpotiTheme.type.label, color = SpotiTheme.colors.onAccent)
                }
            }
        }
    }
}

/** [text] lower-cased with its accents taken off, đ included, for matching what is typed without them. */
private fun folded(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace('đ', 'd')
