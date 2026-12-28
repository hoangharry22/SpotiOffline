package com.spotioffline.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.model.Track
import com.spotioffline.feature.playback.PlaybackController
import com.spotioffline.feature.scanner.MediaScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.feature.music.mix.Mix
import com.spotioffline.feature.music.mix.MixGenerator
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import com.spotioffline.feature.scanner.LyricsReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/**
 * The one view model every music screen shares: it hands out the library and the player, and wraps the
 * few calls that need a coroutine. Screens read the repository's flows directly.
 */
@HiltViewModel
class MusicViewModel @Inject constructor(
    val library: LibraryRepository,
    val playback: PlaybackController,
    val scanner: MediaScanner,
    private val lyricsReader: LyricsReader,
) : ViewModel() {

    /** The playing song's lyrics, read from the device when the song changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lyrics: StateFlow<LyricsState> = combine(
        playback.playbackState.map { it.currentTrackId }.distinctUntilChanged(),
        library.tracksById,
    ) { id, byId -> id?.let(byId::get)?.path }
        .distinctUntilChanged()
        .transformLatest { path ->
            emit(LyricsState.Loading)
            emit(path?.let { lyricsReader.read(it) }?.let(LyricsState::of) ?: LyricsState.None)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsState.Loading)

    /** Today's generated mixes, rebuilt when the library or the listening history changes. */
    val mixes: StateFlow<List<Mix>> = combine(
        library.tracks,
        library.mostPlayedTracks(),
        library.recentlyPlayedTracks(),
    ) { all, top, recent ->
        MixGenerator.generate(
            library = (all as? LibraryContent.Ready)?.items.orEmpty(),
            mostPlayed = (top as? LibraryContent.Ready)?.items.orEmpty(),
            recentlyPlayed = (recent as? LibraryContent.Ready)?.items.orEmpty(),
            daySeed = LocalDate.now().toEpochDay(),
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun play(tracks: List<Track>, index: Int = 0, parent: PlaybackParent? = null, shuffled: Boolean? = null) {
        if (tracks.isEmpty()) return
        playback.playTracks(tracks, index.coerceIn(tracks.indices), parent, shuffled)
    }

    fun shuffle(tracks: List<Track>, parent: PlaybackParent? = null) {
        if (tracks.isEmpty()) return
        play(tracks, playback.shuffleStartIn(tracks), parent, shuffled = true)
    }

    fun playNext(tracks: List<Track>) = playback.playNext(tracks)

    fun addToQueue(tracks: List<Track>) = playback.addToQueue(tracks)

    fun addToPlaylist(playlistId: Long, tracks: List<Track>) {
        viewModelScope.launch { library.addTracksToPlaylist(playlistId, tracks.map { it.id }) }
    }

    /** Creates a playlist named [name] holding [tracks] (none for an empty one). */
    fun createPlaylist(name: String, tracks: List<Track>) {
        viewModelScope.launch {
            val id = library.createPlaylist(name) ?: return@launch
            if (tracks.isNotEmpty()) library.addTracksToPlaylist(id, tracks.map { it.id })
        }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch { library.renamePlaylist(playlistId, name) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { library.deletePlaylist(playlistId) }
    }

    fun removeFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { library.removeTracksFromPlaylist(playlistId, listOf(trackId)) }
    }

    fun toggleFavorite(trackId: Long) {
        val isFavorite = trackId in library.favoriteTrackIds.value
        viewModelScope.launch { library.setFavorite(trackId, !isFavorite) }
    }
}
