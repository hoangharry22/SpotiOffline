package com.spotioffline.core.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.component.CategoryTile
import com.spotioffline.core.ui.component.CollectionHeader
import com.spotioffline.core.ui.component.FilterChipRow
import com.spotioffline.core.ui.component.MediaCard
import com.spotioffline.core.ui.component.MiniPlayer
import com.spotioffline.core.ui.component.OutlinePillButton
import com.spotioffline.core.ui.component.PlayButton
import com.spotioffline.core.ui.component.SectionHeader
import com.spotioffline.core.ui.component.Shelf
import com.spotioffline.core.ui.component.ShortcutTile
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.component.TrackRow
import com.spotioffline.core.ui.component.TrackRowPlaceholder
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

/** A sample of an item to show, with a real cover when one is available. */
data class GallerySample(val title: String, val subtitle: String, val cover: Any?)

/**
 * Every design-system component on one scrolling page - a developer screen for checking the look on a
 * real device. Pass real [samples] (from the library) so covers and colours are true to life.
 */
@Composable
fun ComponentGallery(samples: List<GallerySample>, modifier: Modifier = Modifier) {
    val items = samples.ifEmpty { List(6) { GallerySample("Sample title ${it + 1}", "Sample artist", null) } }
    var playing by remember { mutableStateOf(false) }
    var chip by remember { mutableStateOf<String?>("Playlists") }
    var shuffle by remember { mutableStateOf(true) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            CollectionHeader(
                title = items[0].title,
                subtitle = "Collection header · ${items.size} songs",
                coverModel = items[0].cover,
                isPlaying = playing,
                onPlay = { playing = !playing },
                actions = {
                    SpotiIconButton(SpotiIcons.HeartOutline, null, {})
                    SpotiIconButton(SpotiIcons.Shuffle, null, { shuffle = !shuffle }, active = shuffle)
                    SpotiIconButton(SpotiIcons.More, null, {})
                },
            )
        }
        item { SectionHeader("Filter chips") }
        item { FilterChipRow(listOf("Playlists", "Albums", "Artists", "Folders"), chip, { it }, { chip = it }) }
        item { SectionHeader("Shortcut tiles") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.take(4).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { ShortcutTile(it.title, it.cover, {}, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Shelf("Media cards") {
                items(items) { MediaCard(it.title, it.subtitle, it.cover, {}) }
            }
        }
        item {
            Shelf("Artist cards") {
                items(items) { MediaCard(it.subtitle, null, it.cover, {}, circular = true, width = 120.dp) }
            }
        }
        item { SectionHeader("Category tiles") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Pop", "Ballad", "Rock", "Bolero").chunked(2).forEachIndexed { row, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEachIndexed { i, name ->
                            CategoryTile(name, items.getOrNull(row * 2 + i)?.cover, {}, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { SectionHeader("Buttons") }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayButton(playing, { playing = !playing })
                PlayButton(playing, { playing = !playing }, size = 40.dp)
                OutlinePillButton("Shuffle", {})
                SpotiIconButton(SpotiIcons.Repeat, null, {}, active = true)
                SpotiIconButton(SpotiIcons.Timer, null, {})
            }
        }
        item { SectionHeader("Track rows") }
        items(items.take(4)) { TrackRow(it.title, it.subtitle, {}, coverModel = it.cover, isCurrent = it == items[1], onMore = {}) }
        items(items.take(3).withIndex().toList()) { (i, s) -> TrackRow(s.title, s.subtitle, {}, index = i + 1, onMore = {}) }
        item { SectionHeader("Loading placeholders") }
        items(3) { TrackRowPlaceholder() }
        item { SectionHeader("Mini player") }
        item {
            MiniPlayer(items[2].title, items[2].subtitle, items[2].cover, playing, 0.4f, {}, { playing = !playing }, isFavorite = true, onToggleFavorite = {})
            Spacer(Modifier.height(16.dp))
            Text("Typography: display", style = SpotiTheme.type.display, color = SpotiTheme.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}
