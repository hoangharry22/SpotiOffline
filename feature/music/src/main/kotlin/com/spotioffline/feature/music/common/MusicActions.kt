package com.spotioffline.feature.music.common

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.model.Playlist
import com.spotioffline.core.model.Track
import com.spotioffline.core.ui.component.ConfirmDialog
import com.spotioffline.core.ui.component.OptionsSheet
import com.spotioffline.core.ui.component.SheetOption
import com.spotioffline.core.ui.component.TextInputDialog
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.navigation.Route

/**
 * What any screen can ask of the shell without being handed callbacks: open a song's options, or start
 * one of the playlist dialogs. The shell draws whichever sheet or dialog is open.
 */
@Stable
class MusicActions(val navigate: (Route) -> Unit) {
    /** A song's options, and the playlist it was opened from (to offer removing it from there). */
    var trackOptions by mutableStateOf<Pair<Track, Long?>?>(null)
    var addToPlaylist by mutableStateOf<List<Track>?>(null)
    var newPlaylist by mutableStateOf<List<Track>?>(null)
    var renaming by mutableStateOf<Playlist?>(null)
    var deleting by mutableStateOf<Playlist?>(null)
    /** The song whose tags are being edited. */
    var editingTags by mutableStateOf<Track?>(null)
    /** The playlist songs are being picked for. */
    var addingSongsTo by mutableStateOf<Playlist?>(null)

    fun openTrackOptions(track: Track, fromPlaylistId: Long? = null) {
        trackOptions = track to fromPlaylistId
    }
}

val LocalMusicActions = staticCompositionLocalOf<MusicActions> { error("MusicActions not provided") }

/** Draws the sheet or dialog [actions] has open, if any. */
@Composable
fun MusicActionsHost(vm: MusicViewModel, actions: MusicActions) {
    val context = LocalContext.current
    val playlists = vm.library.playlists.collectAsStateWithLifecycle().value.itemsOrNull.orEmpty()
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    actions.trackOptions?.let { (track, fromPlaylistId) ->
        val playingNext = stringResource(R.string.playing_next)
        val addedToQueue = stringResource(R.string.added_to_queue)
        val fromPlaylist = playlists.firstOrNull { it.id == fromPlaylistId && !it.isBuiltIn }
        val fromPlaylistName = fromPlaylist?.let { playlistTitle(it) }
        val removedMessage = fromPlaylistName?.let { stringResource(R.string.removed_from_playlist, it) }
        OptionsSheet(
            title = track.title,
            subtitle = track.artist,
            coverModel = track.coverArtUri,
            onDismiss = { actions.trackOptions = null },
            options = buildList {
                add(SheetOption(stringResource(R.string.action_play_next), SpotiIcons.PlayNext, {
                    vm.playNext(listOf(track))
                    toast(playingNext)
                }))
                add(SheetOption(stringResource(R.string.action_add_to_queue), SpotiIcons.Queue, {
                    vm.addToQueue(listOf(track))
                    toast(addedToQueue)
                }))
                add(SheetOption(stringResource(R.string.action_add_to_playlist), SpotiIcons.AddToPlaylist, { actions.addToPlaylist = listOf(track) }))
                if (fromPlaylist != null && removedMessage != null) {
                    add(SheetOption(stringResource(R.string.action_remove_from_playlist), SpotiIcons.Remove, {
                        vm.removeFromPlaylist(fromPlaylist.id, track.id)
                        toast(removedMessage)
                    }))
                }
                add(SheetOption(stringResource(R.string.action_go_to_album), SpotiIcons.Album, { actions.navigate(Route.Album(track.albumId)) }))
                add(SheetOption(stringResource(R.string.action_go_to_artist), SpotiIcons.Artist, { actions.navigate(Route.Artist(track.artistId)) }))
                // Last, as the one that changes the file itself.
                if (vm.tagEditor.canEdit(track)) add(SheetOption(stringResource(R.string.action_edit_tags), SpotiIcons.Edit, { actions.editingTags = track }))
            },
        )
    }

    actions.addingSongsTo?.let { playlist -> AddSongsScreen(vm, playlist, onClose = { actions.addingSongsTo = null }) }

    actions.editingTags?.let { track -> TagEditorScreen(vm, track, onClose = { actions.editingTags = null }) }

    actions.addToPlaylist?.let { tracks ->
        val editable = playlists.filter { !it.isBuiltIn }
        val addedMessages = editable.associate { it.id to stringResource(R.string.added_to_playlist, it.name) }
        OptionsSheet(
            title = stringResource(R.string.action_add_to_playlist),
            subtitle = tracks.singleOrNull()?.title,
            coverModel = tracks.firstOrNull()?.coverArtUri,
            onDismiss = { actions.addToPlaylist = null },
            options = listOf(SheetOption(stringResource(R.string.new_playlist), SpotiIcons.Add, { actions.newPlaylist = tracks })) +
                editable.map { p ->
                    SheetOption(p.name, SpotiIcons.Music, {
                        vm.addToPlaylist(p.id, tracks)
                        toast(addedMessages.getValue(p.id))
                    })
                },
        )
    }

    actions.newPlaylist?.let { tracks ->
        TextInputDialog(
            title = stringResource(R.string.create_playlist),
            initial = stringResource(R.string.playlist_default_name),
            confirm = stringResource(R.string.create),
            cancel = stringResource(R.string.cancel),
            onConfirm = { name ->
                vm.createPlaylist(name, tracks)
                actions.newPlaylist = null
            },
            onDismiss = { actions.newPlaylist = null },
        )
    }

    actions.renaming?.let { playlist ->
        TextInputDialog(
            title = stringResource(R.string.rename_playlist),
            initial = playlist.name,
            confirm = stringResource(R.string.save),
            cancel = stringResource(R.string.cancel),
            onConfirm = { name ->
                vm.renamePlaylist(playlist.id, name)
                actions.renaming = null
            },
            onDismiss = { actions.renaming = null },
        )
    }

    actions.deleting?.let { playlist ->
        ConfirmDialog(
            title = stringResource(R.string.delete_playlist),
            message = stringResource(R.string.delete_playlist_message, playlist.name),
            confirm = stringResource(R.string.delete),
            cancel = stringResource(R.string.cancel),
            onConfirm = { vm.deletePlaylist(playlist.id) },
            onDismiss = { actions.deleting = null },
        )
    }
}
