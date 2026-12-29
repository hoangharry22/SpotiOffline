package com.spotioffline.feature.music

import androidx.lifecycle.ViewModel
import android.content.Context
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
import com.spotioffline.feature.playback.PlaybackUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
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
    private val librarySettings: com.spotioffline.core.datastore.LibrarySettings,
    private val lyricsReader: LyricsReader,
    val tagEditor: com.spotioffline.feature.scanner.TagEditor,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
) : ViewModel() {

    /** Counts the songs whose tags were saved here, so the playing song's lyrics are read again after its are. */
    private val tagsSaved = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Writes [tags] - and [cover], if new - into [track]'s file, then reads the library again. */
    suspend fun saveTags(track: com.spotioffline.core.model.Track, tags: com.spotioffline.feature.scanner.EditableTags, cover: com.spotioffline.feature.scanner.NewCover?): Boolean =
        tagEditor.write(track, tags, cover).also { if (it) tagsSaved.value++ }

    /** The playing song's lyrics, read from the device when the song changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lyrics: StateFlow<LyricsState> = combine(
        playback.playbackState.map { it.currentTrackId }.distinctUntilChanged(),
        library.tracksById,
        tagsSaved,
    ) { id, byId, saves -> id?.let(byId::get)?.path?.let { it to saves } }
        .distinctUntilChanged()
        .transformLatest { path ->
            emit(LyricsState.Loading)
            emit(path?.let { lyricsReader.read(it.first) }?.let(LyricsState::of) ?: LyricsState.None)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsState.Loading)

    /** The folders left out of the library: never scanned, and their songs gone from every list. */
    val excludedFolders: kotlinx.coroutines.flow.Flow<Set<String>> get() = librarySettings.excludedFolders.flow

    /** Leaves [path] out of the library, then rescans so its songs leave every list at once. */
    fun excludeFolder(path: String) = viewModelScope.launch {
        librarySettings.addExcludedFolders(listOf(path))
        runCatching { scanner.rescan() }
    }

    /** Takes [path] back into the library, then rescans so its songs come back. */
    fun includeFolder(path: String) = viewModelScope.launch {
        librarySettings.removeExcludedFolders(listOf(path))
        runCatching { scanner.rescan() }
    }

    /** The Library's chosen tab, kept while the Library is off screen. */
    val libraryFilter = androidx.compose.runtime.mutableStateOf(com.spotioffline.feature.music.library.LibraryFilter.Playlists)

    private val prefs = appContext.getSharedPreferences("library_ui", Context.MODE_PRIVATE)

    /** Whether the Library shows a grid; remembered across launches. */
    val libraryGrid = object : androidx.compose.runtime.MutableState<Boolean> {
        private val state = androidx.compose.runtime.mutableStateOf(prefs.getBoolean("grid", false))
        override var value: Boolean
            get() = state.value
            set(v) { state.value = v; prefs.edit().putBoolean("grid", v).apply() }
        override fun component1() = value
        override fun component2(): (Boolean) -> Unit = { value = it }
    }

    /** How far the Library's row of tabs is scrolled sideways. */
    val libraryChipScroll = androidx.compose.foundation.ScrollState(0)

    /** Whether the full player shows the visualizer; remembered across launches. */
    val visualizerEnabled = object : androidx.compose.runtime.MutableState<Boolean> {
        private val state = androidx.compose.runtime.mutableStateOf(prefs.getBoolean("visualizer", true))
        override var value: Boolean
            get() = state.value
            set(v) { state.value = v; prefs.edit().putBoolean("visualizer", v).apply() }
        override fun component1() = value
        override fun component2(): (Boolean) -> Unit = { value = it }
    }

    /** Which look the visualizer has, when on; remembered across launches. */
    val visualizerStyle = object : androidx.compose.runtime.MutableState<com.spotioffline.feature.music.player.VisualizerStyle> {
        private val styles = com.spotioffline.feature.music.player.VisualizerStyle.entries
        private val state = androidx.compose.runtime.mutableStateOf(styles.getOrElse(prefs.getInt("visualizer_style", 0)) { styles[0] })
        override var value: com.spotioffline.feature.music.player.VisualizerStyle
            get() = state.value
            set(v) { state.value = v; prefs.edit().putInt("visualizer_style", v.ordinal).apply() }
        override fun component1() = value
        override fun component2(): (com.spotioffline.feature.music.player.VisualizerStyle) -> Unit = { value = it }
    }

    /** Where each Library list was scrolled to - by tab and layout - so coming back lands on the same spot. */
    private val libraryScroll = mutableMapOf<String, androidx.compose.foundation.lazy.grid.LazyGridState>()
    fun libraryScrollState(key: String) = libraryScroll.getOrPut(key) { androidx.compose.foundation.lazy.grid.LazyGridState() }

    /**
     * Each opened collection's songs, kept for a while after its screen closes: going back into it is instant,
     * and the screen never waits on the database during its opening animation more than once.
     */
    private val collectionTracks = mutableMapOf<Any, StateFlow<LibraryContent<Track>>>()
    fun collectionTracks(key: Any, load: () -> kotlinx.coroutines.flow.Flow<LibraryContent<Track>>): StateFlow<LibraryContent<Track>> =
        collectionTracks.getOrPut(key) { load().stateIn(viewModelScope, SharingStarted.WhileSubscribed(300_000), LibraryContent.Loading) }

    /**
     * The player's state without the playhead, which moves twice a second while playing: what every screen but
     * the mini and full player watches, so they are not redrawn as the song plays on.
     */
    val playbackStill: StateFlow<PlaybackUiState> = playback.playbackState
        .map { it.copy(positionMs = 0L) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), playback.playbackState.value.copy(positionMs = 0L))

    /**
     * The listening history today's mixes are built from: taken the first time it is known each day and kept,
     * so playing a song from a mix does not reshuffle every mix under the listener. A new day takes it again.
     */
    private var mixHistory: Triple<Long, List<Track>, List<Track>>? = null

    /** Today's generated mixes, rebuilt when the library changes or the day turns. */
    val mixes: StateFlow<List<Mix>> = combine(
        library.tracks,
        library.mostPlayedTracks(),
        library.recentlyPlayedTracks(),
    ) { all, top, recent ->
        val day = LocalDate.now().toEpochDay()
        val history = mixHistory?.takeIf { it.first == day }
            ?: run {
                if (top !is LibraryContent.Ready || recent !is LibraryContent.Ready) return@combine null
                Triple(day, top.items, recent.items).also { mixHistory = it }
            }
        MixGenerator.generate(
            library = (all as? LibraryContent.Ready)?.items ?: return@combine null,
            mostPlayed = history.second,
            recentlyPlayed = history.third,
            daySeed = day,
        )
    }
        .filterNotNull()
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // The widget's rows of lists fall back on today's mixes, so it is handed them as they are made.
        viewModelScope.launch {
            mixes.collect { all ->
                playback.publishWidgetMixes(
                    all.map { mix ->
                        com.spotioffline.feature.playback.WidgetMix(
                            if (mix.isDiscover) appContext.getString(com.spotioffline.feature.playback.R.string.widget_discover_mix) else appContext.getString(com.spotioffline.feature.playback.R.string.widget_daily_mix, mix.index),
                            mix.tracks.firstNotNullOfOrNull { it.coverArtUri },
                            mix.tracks.map { it.id },
                        )
                    },
                )
            }
        }
    }

    fun play(tracks: List<Track>, index: Int = 0, parent: PlaybackParent? = null, shuffled: Boolean? = null) {
        if (tracks.isEmpty()) return
        playback.playTracks(tracks, index.coerceIn(tracks.indices), parent, shuffled)
    }

    fun shuffle(tracks: List<Track>, parent: PlaybackParent? = null) {
        if (tracks.isEmpty()) return
        // A song playing now plays on, with the list shuffled in behind it.
        if (playback.shuffleBehindCurrent(tracks, parent)) return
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
