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
) : ViewModel() {

    fun play(tracks: List<Track>, index: Int = 0, parent: PlaybackParent? = null, shuffled: Boolean? = null) {
        if (tracks.isEmpty()) return
        playback.playTracks(tracks, index.coerceIn(tracks.indices), parent, shuffled)
    }

    fun shuffle(tracks: List<Track>, parent: PlaybackParent? = null) {
        if (tracks.isEmpty()) return
        play(tracks, playback.shuffleStartIn(tracks), parent, shuffled = true)
    }

    fun toggleFavorite(trackId: Long) {
        val isFavorite = trackId in library.favoriteTrackIds.value
        viewModelScope.launch { library.setFavorite(trackId, !isFavorite) }
    }
}
