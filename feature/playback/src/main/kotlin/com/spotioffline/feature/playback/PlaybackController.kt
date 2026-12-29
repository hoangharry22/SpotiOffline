package com.spotioffline.feature.playback

import com.spotioffline.core.data.itemsOrNull
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.model.playbackParentOf
import kotlinx.coroutines.withTimeoutOrNull
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.spotioffline.core.common.lifecycle.isAppInForeground
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.data.quickplay.QuickPlaySourceRepository
import com.spotioffline.core.data.taste.TasteShuffle
import com.spotioffline.core.data.taste.TasteSignal
import com.spotioffline.core.data.taste.TasteSignals
import com.spotioffline.core.database.dao.QueueItemDao
import com.spotioffline.core.database.entity.QueueItemEntity
import com.spotioffline.core.datastore.PlaybackSettings
import com.spotioffline.core.datastore.QuickPlayMode
import com.spotioffline.core.datastore.QuickPlaySettings
import com.spotioffline.core.datastore.ShuffleSettings
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.model.RepeatCount
import com.spotioffline.core.model.RepeatMode
import com.spotioffline.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI-facing façade over the [PlaybackService]'s media session.
 *
 * Connects to the service via a [MediaController], forwards transport commands to it, and
 * republishes its state as a [StateFlow] of [PlaybackUiState] for observers (e.g. a ViewModel)
 * to collect. Also owns queue persistence (save on every relevant player event, restore once per
 * process on first connect) - ported from Fossify's `PlayerListener`/`AudioHelper` queue table.
 */
@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queueItemDao: QueueItemDao,
    private val repository: LibraryRepository,
    private val playbackSettings: PlaybackSettings,
    private val shuffleSettings: ShuffleSettings,
    private val tasteShuffle: TasteShuffle,
    private val quickPlaySettings: QuickPlaySettings,
    private val quickPlaySources: QuickPlaySourceRepository,
    private val repeatCounter: RepeatCounter,
    private val tasteSignals: TasteSignals,
    private val playbackPlayhead: PlaybackPlayhead,
    private val listProgress: ListProgressStore,
    private val widgetShelf: WidgetShelf,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var positionPollJob: Job? = null

    // The player's repeat int cannot tell RepeatMode.ONE from STOP_AFTER_CURRENT, so the stored
    // mode is what the UI is told about.
    @Volatile private var storedRepeatMode: RepeatMode = playbackSettings.repeatMode.value

    // How many screens hold the playing track - see holdCurrentTrack.
    private var trackHolds = 0

    // Read from the setting rather than held only in memory, so a queue restored on a cold start is
    // still playing from the collection it was started from.
    @Volatile private var storedParent: PlaybackParent? = playbackSettings.playbackParent.value

    /**
     * The list the player's queue is from, as far as keeping its progress goes: changed the moment a new list is
     * started, so a queue is never saved under the list it is replacing - [storedParent] follows only once stored.
     */
    private var listParent: PlaybackParent? = storedParent

    /** Every list left part way, by its parent's storage key - what offers to take one up again. */
    val listProgresses: StateFlow<Map<String, ListProgress>> get() = listProgress.all

    private val hasRestoredQueue = AtomicBoolean(false)

    /** Whether the queue put back is still to be prepared - see [restoreSavedQueue]. */
    private var isRestoredQueueUnprepared = false

    /**
     * Whether any of the app's screens is started - what a queue put back waits for to be prepared while the
     * session does not persist, see [PlaybackSettings.persistedPlaybackNotification].
     */
    private var isAppInFront = false

    /** The videos handed over to be listened to, by media id - for one the library does not hold to be watched again. */
    private var handedOverVideos: Map<String, Track> = emptyMap()

    /**
     * Whether the queue is a watched one, here only to be listened to - see [listenToWatchedVideo]: the music's own stays saved,
     * never written over, and comes back once this one ends, is swiped away or is watched again.
     */
    private var isListeningToVideo = false

    /** Whether the music had a queue as [isListeningToVideo] began - with none, none comes back. */
    private var hasQueueToReturnTo = false

    /** Whether the video listened to is watched again as the app is come back to - left by its floating window. */
    private var watchesOnReturn = false

    /** Whether the app has been left since, for [watchOnReturn] to answer. */
    private var isReturnDue = false

    /** Whether the queue is known - see [PlaybackUiState.isReady]. */
    private var isQueueSettled = false

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    /** Whether anything is on, playing or paused - a song, or a video being watched - for what is added to play after. */
    val hasPlayback: StateFlow<Boolean> = playbackState.map { it.currentTrackId != null }
        .stateIn(scope, SharingStarted.Eagerly, false)

    // Owned here, process-wide, so a timer set from one screen keeps running whichever screen is open.
    private val sleepTimerHolder = SleepTimer(scope) {
        controller?.pause()
    }
    val sleepTimer: StateFlow<SleepTimerState> = sleepTimerHolder.state

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startPositionPolling() else stopPositionPolling()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Another queue started - a video handed over, say - is no track's end.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) sleepTimerHolder.onTrackEnd()
            // The speed is a video's, and there is no other to set here: the music queued after it plays as it is.
            if (mediaItem?.isVideo == false) controller?.playAtSpeed(1f)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) sleepTimerHolder.onTrackEnd()
        }

        // Ported from Fossify's PlayerListener.onEvents: recompute UI state and re-save the
        // queue on essentially every relevant player event - not on a timer.
        override fun onEvents(player: Player, events: Player.Events) {
            val mediaController = controller ?: return
            if (isListeningToVideo && (mediaController.playbackState == Player.STATE_ENDED || mediaController.mediaItemCount == 0)) {
                returnToSavedQueue(mediaController)
                return
            }
            if (events.containsAny(
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TRACKS_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_AVAILABLE_COMMANDS_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                )
            ) {
                updateUiState(mediaController)
            }
            if (events.containsAny(
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TRACKS_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                )
            ) {
                persistQueueState(mediaController)
            }
        }
    }

    init {
        scope.launch {
            playbackSettings.repeatMode.flow.collect { mode ->
                storedRepeatMode = mode
                controller?.let(::updateUiState)
            }
        }

        // Counted down by the service as the song comes round - see RepeatCounter.
        scope.launch {
            repeatCounter.count.collect { controller?.let(::updateUiState) }
        }

        // This class is the only writer, so collecting is how the stored value reaches the UI once
        // the settings have loaded - the same path the repeat mode takes.
        scope.launch {
            playbackSettings.playbackParent.flow.collect { parent ->
                storedParent = parent
                controller?.let(::updateUiState)
            }
        }

        scope.launch {
            isAppInForeground().collect { inForeground ->
                isAppInFront = inForeground
                if (inForeground) prepareRestoredQueue()
                if (!inForeground) isReturnDue = isListeningToVideo && watchesOnReturn
            }
        }

        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                val mediaController = future.get()
                controller = mediaController
                // A hold asked for before the player was reached is handed over now.
                if (trackHolds > 0) sendTrackHold()
                mediaController.addListener(playerListener)
                updateUiState(mediaController)
                if (mediaController.isPlaying) startPositionPolling()
                restoreQueueIfNeeded(mediaController)
            },
            MoreExecutors.directExecutor(),
        )
    }

    /**
     * Builds a fresh queue from [tracks] and starts playback at [startIndex].
     *
     * [parent] is the collection those tracks came from, which is what every list marks as playing -
     * null for a queue that stands for the whole library rather than one collection. It is written
     * down with the queue, so the list playing when the app closes is still the one marked on the
     * next launch.
     *
     * [shuffled] turns shuffle on or off for the new queue - Auxio's explicit Play and Shuffle - or,
     * when null, the way tapping a row does: shuffle stays as it was while the user keeps shuffle, and
     * is turned off otherwise - Auxio's implicit shuffle. Shuffled, [startIndex] still plays first and
     * the rest follow in random order; the queue itself keeps the order it was given. It plays from
     * [startPositionMs] into the track at [startIndex].
     *
     * Started at a video, it is watched instead, on a player of its own - see [VideoPlayback] - this queue simply pausing
     * where it is. [opensFloating] has the video player open in its floating window.
     */
    fun playTracks(
        tracks: List<Track>,
        startIndex: Int,
        parent: PlaybackParent? = null,
        shuffled: Boolean? = null,
        startPositionMs: Long = 0L,
        opensFloating: Boolean = false,
    ) {
        val mediaController = controller ?: return
        persistQueueState(mediaController)
        listParent = parent
        widgetShelf.noteList(parent)
        scope.launch { playbackSettings.setPlaybackParent(parent) }
        startQueue(mediaController, tracks.map { it.toMediaItem(parent) }, startIndex, startPositionMs, shuffled)
    }

    /**
     * Goes on with [track], chosen again from the list it is already playing from: a video playing as audio is watched
     * again, in the video player - see [watchCurrent] - and music pauses or resumes.
     */
    fun reselect(track: Track) {
        togglePlayPause()
    }

    private fun startQueue(
        mediaController: MediaController,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
        shuffled: Boolean?,
    ) {
        leaveListenedVideo(mediaController)
        val shuffle = shuffled ?: (shuffleSettings.keepShuffle.value && mediaController.shuffleModeEnabled)
        // Before the items, so the player builds the new shuffle order around startIndex.
        if (shuffle != mediaController.shuffleModeEnabled) setShuffleEnabled(shuffle)
        // A row tapped, rather than a list played or shuffled whole: its song was asked for.
        val items = if (shuffled == null) mediaItems.mapIndexed { index, item -> if (index == startIndex) item.asChosen() else item } else mediaItems
        startItems(mediaController, items, startIndex, startPositionMs, speed = 1f)
    }

    private fun startItems(mediaController: MediaController, items: List<MediaItem>, startIndex: Int, startPositionMs: Long, speed: Float) {
        mediaController.playAtSpeed(speed)
        mediaController.setMediaItems(items, startIndex, startPositionMs)
        mediaController.prepare()
        mediaController.play()
    }

    /** Ends a video's stay in the music player, what is the music's - its collection, its shuffle - as it was. */
    private fun leaveListenedVideo(mediaController: MediaController) {
        if (!isListeningToVideo) return
        isListeningToVideo = false
        storedParent = playbackSettings.playbackParent.value
        mediaController.shuffleModeEnabled = shuffleSettings.enabled.value
    }

    private fun MediaController.playAtSpeed(speed: Float) {
        if (playbackParameters.speed != speed) setPlaybackSpeed(speed)
    }

    /** Swaps whatever plays for the saved queue - the music's, never written over by what replaced it - paused. */
    private fun returnToSavedQueue(mediaController: MediaController) {
        val wasListeningToVideo = isListeningToVideo
        leaveListenedVideo(mediaController)
        mediaController.stop()
        mediaController.clearMediaItems()
        mediaController.playAtSpeed(1f)
        if (wasListeningToVideo && !hasQueueToReturnTo) return
        // Set aside just now rather than as the app closed, it comes back whatever an opening starts with.
        scope.launch { restoreSavedQueue(mediaController, evenIfNotKept = wasListeningToVideo) }
    }

    /** Where shuffling [tracks] whole starts - see [TasteShuffle]. */
    fun shuffleStartIn(tracks: List<Track>): Int = tasteShuffle.startIn(tracks)

    /**
     * Shuffles [tracks] in behind the song playing now, which plays on where it is, uninterrupted, at the head of the
     * queue. Turning shuffle off afterwards leaves [tracks] in their own order, with that song where it is in them -
     * or ahead of them, when it is not one of them. Returns false, changing nothing, when nothing is playing: then the
     * list is to be started as usual.
     */
    fun shuffleBehindCurrent(tracks: List<Track>, parent: PlaybackParent? = null): Boolean {
        val mediaController = controller ?: return false
        if (!mediaController.isPlaying || mediaController.mediaItemCount == 0 || tracks.isEmpty()) return false
        val currentId = mediaController.currentMediaItem?.idInSpace
        val items = tracks.map { it.toMediaItem(parent) }
        val at = tracks.indexOfFirst { it.id == currentId }
        val before = if (at >= 0) items.subList(0, at) else emptyList()
        val after = if (at >= 0) items.subList(at + 1, items.size) else items
        persistQueueState(mediaController)
        listParent = parent
        widgetShelf.noteList(parent)
        scope.launch { playbackSettings.setPlaybackParent(parent) }
        // Custom commands run at once, ahead of the player commands below, so this is in place when shuffle comes on.
        mediaController.sendCustomCommand(PlaybackSessionCommands.dealOnShuffleCommand, Bundle.EMPTY)
        // Everything but the playing song goes, and the list comes in around it: the song itself is never touched.
        val current = mediaController.currentMediaItemIndex
        if (current + 1 < mediaController.mediaItemCount) mediaController.removeMediaItems(current + 1, mediaController.mediaItemCount)
        if (current > 0) mediaController.removeMediaItems(0, current)
        if (before.isNotEmpty()) mediaController.addMediaItems(0, before)
        if (after.isNotEmpty()) mediaController.addMediaItems(after)
        // Off and on again, so a fresh order is dealt from the playing song even when shuffle was already on.
        if (mediaController.shuffleModeEnabled) mediaController.shuffleModeEnabled = false
        setShuffleEnabled(true)
        return true
    }

    /** Previous or next, pressed on the widget - with the app closed, once the player is reached. */
    fun skipFromWidget(next: Boolean) {
        scope.launch {
            withTimeoutOrNull(5_000) { while (controller == null) delay(50) } ?: return@launch
            if (next) skipToNext() else skipToPrevious()
        }
    }

    /** Hands today's mixes to the widget, for its rows of lists to fall back on. */
    fun publishWidgetMixes(mixes: List<WidgetMix>) = widgetShelf.setMixes(mixes)

    /**
     * Plays what a list on the widget stands for - see [WidgetShelf]: a list left part way goes on where it stopped,
     * the one playing now plays on, any other starts from its first song; a mix plays as it was made today.
     */
    fun playWidgetTarget(target: String) {
        scope.launch {
            // Opened cold, the player is reached a moment after.
            withTimeoutOrNull(5_000) { while (controller == null) delay(50) } ?: return@launch
            when {
                target.startsWith(WidgetShelf.TARGET_LIST) -> {
                    val parent = playbackParentOf(target.removePrefix(WidgetShelf.TARGET_LIST)) ?: return@launch
                    when {
                        parent == listParent && controller?.currentMediaItem != null -> controller?.play()
                        listProgress.get(parent) != null -> resumeList(parent)
                        else -> {
                            val tracks = repository.collectionTracks(parent).first { it !is LibraryContent.Loading }.itemsOrNull.orEmpty()
                            if (tracks.isNotEmpty()) playTracks(tracks, 0, parent)
                        }
                    }
                }
                target.startsWith(WidgetShelf.TARGET_MIX) -> {
                    val tracks = widgetShelf.mixTracks(target.removePrefix(WidgetShelf.TARGET_MIX).toIntOrNull() ?: return@launch)
                    if (tracks.isNotEmpty()) playTracks(tracks, 0, null)
                }
            }
        }
    }

    /**
     * Takes [parent] up again where it was left: its queue as it was, in the order it played, and the song left part way
     * from the moment it stopped. Where songs of it have gone since, the rest play on in the list's own order from that
     * song; where that song itself is gone, there is nothing to take up and its progress is forgotten.
     */
    fun resumeList(parent: PlaybackParent) {
        val saved = listProgress.get(parent) ?: return
        val mediaController = controller ?: return
        scope.launch {
            val byId = repository.tracksByIds(saved.trackIds).associateBy { it.id }
            val tracks = saved.trackIds.mapNotNull(byId::get)
            val whole = tracks.size == saved.trackIds.size
            val start = if (whole) saved.currentIndex else tracks.indexOfFirst { it.id == saved.currentTrackId }
            if (start < 0) {
                listProgress.remove(parent)
                return@launch
            }
            leaveListenedVideo(mediaController)
            persistQueueState(mediaController)
            listParent = parent
        widgetShelf.noteList(parent)
            scope.launch { playbackSettings.setPlaybackParent(parent) }
            val shuffle = whole && saved.shuffled
            if (shuffle) {
                // Sent ahead of the queue, as custom commands overtake player commands: the player takes the order once
                // the queue it fits arrives.
                val args = Bundle().apply { putIntArray(PlaybackSessionCommands.EXTRA_SHUFFLE_ORDER, saved.shuffleOrder.toIntArray()) }
                mediaController.sendCustomCommand(PlaybackSessionCommands.orderNextQueueCommand, args)
            }
            if (shuffle != mediaController.shuffleModeEnabled) setShuffleEnabled(shuffle)
            startItems(mediaController, tracks.map { it.toMediaItem(parent) }, start, saved.positionMs, speed = 1f)
        }
    }

    /**
     * Keeps where the list playing is - or, once its last song has played out, forgets it: a list heard to the end has
     * nothing to take up again.
     */
    private fun keepListProgress(mediaController: MediaController, timeline: Timeline, position: Long) {
        val parent = listParent ?: return
        val window = Timeline.Window()
        val ids = (0 until timeline.windowCount).map { timeline.getWindow(it, window).mediaItem.mediaId.toLongOrNull() ?: return }
        val current = mediaController.currentMediaItemIndex
        if (current !in ids.indices) return
        val order = ArrayList<Int>(ids.size)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET) {
            order += index
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        val isLast = timeline.getNextWindowIndex(current, Player.REPEAT_MODE_OFF, mediaController.shuffleModeEnabled) == C.INDEX_UNSET
        val duration = mediaController.duration
        val playedOut = mediaController.playbackState == Player.STATE_ENDED || (duration > 0 && position >= duration - LIST_END_SLACK_MS)
        if (isLast && playedOut) {
            listProgress.remove(parent)
        } else {
            listProgress.put(parent, ListProgress(ids, order, mediaController.shuffleModeEnabled, current, position, System.currentTimeMillis()))
        }
    }

    /**
     * Plays what quick play is set to play - every track, a listening history or one collection; see
     * [QuickPlaySourceRepository] - the way it is set to: what the launcher shortcut plays.
     */
    fun quickPlay() {
        scope.launch { quickPlayNow(quickPlaySources.current().parent, quickPlaySettings.mode.value) }
    }

    /**
     * Plays [parent] - every track while it is null - as [mode] says: what the library's quick play button
     * shows, so a tap on it plays exactly that.
     */
    fun quickPlay(parent: PlaybackParent?, mode: QuickPlayMode) {
        scope.launch { quickPlayNow(parent, mode) }
    }

    /**
     * Plays [parent]'s tracks in the order its own list shows them: shuffled from one picked at random -
     * Auxio's `shuffleAll` - or from the first, in order. It is what the queue plays from, so its list is
     * marked as playing, and every track marks none - as playing from the Tracks tab does.
     *
     * Waits for the tracks and for the saved queue to be back, so asked for as the app opens - from the
     * launcher shortcut - it is neither lost nor overwritten by the queue being restored.
     */
    private suspend fun quickPlayNow(parent: PlaybackParent?, mode: QuickPlayMode) {
        val (playedParent, tracks) = quickPlaySources.tracks(parent)
        if (tracks.isEmpty()) return
        playbackState.first { it.isReady }
        when (mode) {
            QuickPlayMode.SHUFFLE -> playTracks(tracks, shuffleStartIn(tracks), playedParent, shuffled = true)
            QuickPlayMode.PLAY -> playTracks(tracks, 0, playedParent, shuffled = false)
        }
    }

    /** Pauses or plays by what the play/pause button shows, so a press always does what it says. */
    @OptIn(UnstableApi::class)
    fun togglePlayPause() {
        val mediaController = controller ?: return
        Util.handlePlayPauseButtonAction(mediaController)
    }

    fun pause() {
        controller?.pause()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    /** The player's position at this moment, for a screen that follows it closer than [playbackState] ticks. */
    fun currentPositionMs(): Long = playhead().positionMs

    /**
     * Where the player is and how it moves, at this moment - see [PlaybackPlayhead]. Read only on the main thread.
     *
     * The player itself, while it is on the song [playbackState] shows; for the moment the two differ as a song changes,
     * the controller's reading of the song shown - so whatever follows it never runs one song's lyrics on another's time.
     */
    fun playhead(): Playhead {
        val state = _playbackState.value
        return playbackPlayhead.read()?.takeIf { it.trackId == state.currentTrackId }
            ?: Playhead(
                trackId = state.currentTrackId,
                positionMs = controller?.currentPosition ?: state.positionMs,
                isAdvancing = false,
                speed = 1f,
                durationMs = state.durationMs,
                jumps = -1,
            )
    }

    /**
     * Moves to the next track - after the last, the first - whatever the repeat mode: a press in the app always skips.
     * On the player itself, as the system's next is hidden while a track repeats - see [PlaybackForwardingPlayer.skip].
     */
    fun skipToNext() {
        skip(TrackSkip.NEXT)
    }

    /** Moves to the previous track - before the first, the last - or rewinds first, where the user has it do so. */
    fun skipToPrevious() {
        skip(TrackSkip.PREVIOUS)
    }

    /** Moves to the track before the current one without rewinding the current one first - what a swipe means. */
    fun skipToPreviousTrack() {
        skip(TrackSkip.PREVIOUS_TRACK)
    }

    private fun skip(skip: TrackSkip) {
        val args = Bundle().apply { putString(PlaybackSessionCommands.EXTRA_SKIP, skip.name) }
        controller?.sendCustomCommand(PlaybackSessionCommands.skipCommand, args)
    }

    fun playQueueItem(mediaItemIndex: Int) {
        val mediaController = controller ?: return
        mediaController.seekToDefaultPosition(mediaItemIndex)
        mediaController.play()
    }

    /**
     * Moves the track at [fromPosition] of the queue to [toPosition] - places in the order it plays, which
     * is the shuffle order while shuffling. Done on the player itself, which alone holds that order.
     */
    fun moveQueueItem(fromPosition: Int, toPosition: Int) {
        val args = Bundle().apply {
            putInt(PlaybackSessionCommands.EXTRA_FROM_POSITION, fromPosition)
            putInt(PlaybackSessionCommands.EXTRA_TO_POSITION, toPosition)
        }
        controller?.sendCustomCommand(PlaybackSessionCommands.moveQueueItemCommand, args)
    }

    /**
     * Takes the item at [mediaItemIndex] out of the queue - on the player itself, as every change to what
     * the queue holds is made. A controller removing it would show the queue at once as it guesses it will
     * be, and media3 guesses without the shuffle order: while shuffling, the queue would be shown in its
     * unshuffled order for a moment before the player's own answer put it back.
     */
    fun removeQueueItem(mediaItemIndex: Int) {
        val mediaController = controller
        if (mediaController != null && mediaItemIndex in 0 until mediaController.mediaItemCount && mediaItemIndex != mediaController.currentMediaItemIndex) {
            mediaController.getMediaItemAt(mediaItemIndex)?.idInSpace
                ?.let { tasteSignals.recordSongs(TasteSignal.UNQUEUED, listOf(it)) }
        }
        val args = Bundle().apply { putInt(PlaybackSessionCommands.EXTRA_MEDIA_ITEM_INDEX, mediaItemIndex) }
        controller?.sendCustomCommand(PlaybackSessionCommands.removeQueueItemCommand, args)
    }

    /**
     * Takes every copy of the tracks [trackIds] name out of the queue - what deleting their files needs,
     * so the player never reaches a file that is gone. On the player itself, as [removeQueueItem] is.
     */
    fun removeFromQueue(trackIds: Set<Long>) {
        val args = Bundle().apply { putLongArray(PlaybackSessionCommands.EXTRA_TRACK_IDS, trackIds.toLongArray()) }
        controller?.sendCustomCommand(PlaybackSessionCommands.removeTracksCommand, args)
    }

    /**
     * Puts [track] back where it was taken from the queue: at [mediaItemIndex] in the player's own order
     * and at [playPosition] in the order it plays - both, so it is back in place shuffled or not.
     */
    fun restoreQueueItem(track: Track, mediaItemIndex: Int, playPosition: Int) {
        val mediaController = controller ?: return
        val args = Bundle().apply {
            putLong(PlaybackSessionCommands.EXTRA_TRACK_ID, track.id)
            putInt(PlaybackSessionCommands.EXTRA_MEDIA_ITEM_INDEX, mediaItemIndex)
            putInt(PlaybackSessionCommands.EXTRA_PLAY_POSITION, playPosition)
        }
        mediaController.sendCustomCommand(PlaybackSessionCommands.restoreQueueItemCommand, args)
    }

    /**
     * Plays [tracks] right after the current track, in play order - moving any already queued rather
     * than repeating them. Starts them instead when nothing is queued. Videos join those being watched - see [enqueue].
     */
    fun playNext(tracks: List<Track>) {
        enqueue(tracks, PlaybackSessionCommands.playNextCommand, TasteSignal.QUEUED_NEXT)
    }

    /**
     * Plays [tracks] after everything else queued - moving any already queued rather than repeating
     * them. Starts them instead when nothing is queued. Videos join those being watched - see [enqueue].
     */
    fun addToQueue(tracks: List<Track>) {
        enqueue(tracks, PlaybackSessionCommands.addToQueueCommand, TasteSignal.QUEUED_LAST)
    }

    /**
     * Adds [added] to what is on, playing or paused alike: videos to the ones being watched, while any are, and everything else to
     * the music player's queue, where a video among songs is heard - so neither is ever closed by adding to the other.
     */
    private fun enqueue(added: List<Track>, command: SessionCommand, signal: TasteSignal) {
        val mediaController = controller ?: return
        tasteSignals.record(signal, added)
        val tracks = added
        val isWatching = false
        if (tracks.isEmpty()) return
        if (mediaController.mediaItemCount == 0) {
            if (isWatching) {
                // Queued under the video being watched, they wait for it.
                mediaController.setMediaItems(tracks.map { it.toMediaItem() })
                mediaController.prepare()
            } else {
                playTracks(tracks, startIndex = 0)
            }
            return
        }
        // Added to, the video listened to is the start of a queue the user is making: the music's from now on, and kept as it is.
        if (isListeningToVideo) {
            isListeningToVideo = false
            scope.launch { playbackSettings.setPlaybackParent(storedParent) }
            setShuffleEnabled(mediaController.shuffleModeEnabled)
        }
        val args = Bundle().apply {
            putLongArray(PlaybackSessionCommands.EXTRA_TRACK_IDS, tracks.map(Track::id).toLongArray())
        }
        mediaController.sendCustomCommand(command, args)
    }

    /**
     * Stops playback and drops the queue, the saved copy included, so nothing comes back on the next launch - or, a video only
     * listened to, drops that alone, the music's queue coming back.
     */
    fun stopAndClearQueue() {
        val mediaController = controller ?: return
        if (isListeningToVideo) {
            returnToSavedQueue(mediaController)
            return
        }
        mediaController.stop()
        mediaController.clearMediaItems()
        scope.launch { playbackSettings.setPlaybackParent(null) }
        scope.launch(Dispatchers.IO) { queueItemDao.clear() }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerHolder.start(minutes)
    }

    fun startSleepTimerAtEndOfTrack() {
        sleepTimerHolder.startAtEndOfTrack()
    }

    fun clearSleepTimer() {
        sleepTimerHolder.clear()
    }

    fun setShuffleEnabled(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
        scope.launch { shuffleSettings.setEnabled(enabled) }
    }

    // Only the stored mode is written; PlaybackService puts it on the player and the notification,
    // and the collector in init hands it to the UI - the same path a notification press takes.
    /**
     * Has the playing track repeat rather than go on to the next, until the returned release is called - for a
     * screen where the track is being worked on, so it is never carried off to another mid-way. Holds add up: the
     * track plays on as the user set it once every one is released. The stored repeat mode is left as it is, and is
     * what is still shown.
     */
    fun holdCurrentTrack(): () -> Unit {
        if (trackHolds++ == 0) sendTrackHold()
        var isReleased = false
        return {
            if (!isReleased) {
                isReleased = true
                if (--trackHolds == 0) sendTrackHold()
            }
        }
    }

    private fun sendTrackHold() {
        val args = Bundle().apply { putBoolean(PlaybackSessionCommands.EXTRA_HOLD, trackHolds > 0) }
        controller?.sendCustomCommand(PlaybackSessionCommands.holdTrackCommand, args)
    }

    /**
     * Has the current track repeat as [count] says, whatever the repeat mode - its choices kept as the next count's - or, null,
     * ends a count under way. The service counts it down and ends it - see [RepeatCounter].
     */
    fun repeatCurrentTrack(count: RepeatCount?) {
        repeatCounter.set(count)
        if (count != null) scope.launch { playbackSettings.setRepeatCount(count) }
    }

    fun cycleRepeatMode() {
        scope.launch { playbackSettings.cycleRepeatMode() }
    }

    @OptIn(UnstableApi::class)
    private fun updateUiState(mediaController: MediaController) {
        val queue = mediaController.queueEntries()
        val currentMediaItemIndex = mediaController.currentMediaItemIndex
        val currentItem = mediaController.currentMediaItem
        val isPrivate = false
        _playbackState.update {
            it.copy(
                isReady = isQueueSettled,
                // Playing as the user asked for it rather than as heard: a newly chosen track stays
                // playing while it buffers, instead of passing through a moment of pause.
                isPlaying = !Util.shouldShowPlayButton(mediaController),
                isBuffering = mediaController.playbackState == Player.STATE_BUFFERING,
                hasEnded = mediaController.playbackState == Player.STATE_ENDED,
                currentTrackId = currentItem?.idInSpace,
                // The Private Folder plays from no collection of the library's.
                parent = if (isPrivate) null else storedParent,
                positionMs = mediaController.currentPosition,
                durationMs = currentDurationMsOrElse(it.durationMs),
                shuffleEnabled = mediaController.shuffleModeEnabled,
                repeatMode = storedRepeatMode,
                repeatCount = repeatCounter.count.value,
                queue = queue,
                currentQueueIndex = queue.indexOfFirst { entry -> entry.mediaItemIndex == currentMediaItemIndex },
                playbackSpeed = mediaController.playbackParameters.speed,
                space = if (isPrivate) PlaybackSpace.Private else PlaybackSpace.Library,
            )
        }
    }

    // Ported from Fossify's AudioHelper.resetQueue: a full delete-and-reinsert of the queue table
    // on every save, keeping it trivially consistent with the player's current timeline.
    private fun persistQueueState(mediaController: MediaController): Job? {
        if (isListeningToVideo) return null
        val currentItem = mediaController.currentMediaItem ?: return null
        val currentId = currentItem.mediaId.toLongOrNull() ?: return null
        val timeline = mediaController.currentTimeline
        if (timeline.isEmpty) return null
        val position = mediaController.currentPosition
        val window = Timeline.Window()
        val shufflePositions = IntArray(timeline.windowCount)
        var shuffledIndex = timeline.getFirstWindowIndex(true)
        for (shufflePosition in shufflePositions.indices) {
            shufflePositions[shuffledIndex] = shufflePosition
            shuffledIndex = timeline.getNextWindowIndex(shuffledIndex, Player.REPEAT_MODE_OFF, true)
        }
        val items = (0 until timeline.windowCount).mapNotNull { index ->
            val id = timeline.getWindow(index, window).mediaItem.mediaId.toLongOrNull()
                ?: return@mapNotNull null
            QueueItemEntity(
                trackId = id,
                trackOrder = index,
                isCurrent = id == currentId,
                lastPositionMs = if (id == currentId) position else 0L,
                shufflePosition = shufflePositions[index],
            )
        }
        if (items.isEmpty()) return null
        keepListProgress(mediaController, timeline, position)
        return scope.launch(Dispatchers.IO) { queueItemDao.resetQueue(items) }
    }

    /**
     * Saves the queue where it is, to the millisecond, for an update about to end the app - see [PlaybackHandover] -
     * and says whether it was playing.
     */
    internal suspend fun keepForUpdate(): Boolean = withContext(Dispatchers.Main.immediate) {
        val mediaController = controller ?: return@withContext false
        persistQueueState(mediaController)?.join()
        // What is saved is the music, not the video listened to: nothing to play on by itself.
        !isListeningToVideo && !Util.shouldShowPlayButton(mediaController)
    }

    // Ported from Fossify's Player.maybePreparePlayer: restore is triggered by the first
    // MediaController to connect, guarded so it only ever runs once per process and only when
    // nothing is already loaded (e.g. the service survived and already has a queue).
    private fun restoreQueueIfNeeded(mediaController: MediaController) {
        if (mediaController.currentMediaItem != null || !hasRestoredQueue.compareAndSet(false, true)) {
            settleQueue(mediaController)
            return
        }
        scope.launch {
            restoreSavedQueue(mediaController)
            settleQueue(mediaController)
        }
    }

    private suspend fun restoreSavedQueue(mediaController: MediaController, evenIfNotKept: Boolean = false) {
        // Turned off, every opening starts with an empty queue.
        if (!evenIfNotKept && !playbackSettings.restoresQueue.value) return
        val savedQueue = loadSavedQueue(queueItemDao, repository, storedParent) ?: return
        // Something started while it was being read is what the user asked for since.
        if (mediaController.mediaItemCount > 0) return
        // Ahead of the items, so the order is waiting on the player when they arrive.
        savedQueue.shuffleOrder?.let { order ->
            val args = Bundle().apply { putIntArray(PlaybackSessionCommands.EXTRA_SHUFFLE_ORDER, order) }
            mediaController.sendCustomCommand(PlaybackSessionCommands.restoreShuffleOrderCommand, args)
        }
        mediaController.setMediaItems(savedQueue.mediaItems, savedQueue.currentIndex, savedQueue.startPositionMs)
        // A prepared queue shows its notification, and the process also starts for what runs in the background -
        // an update check, a widget drawn again. So while the session does not persist, it is prepared only once
        // the app is in front, or by a press of play - which prepares whatever it plays.
        isRestoredQueueUnprepared = true
        if (isAppInFront || playbackSettings.persistedPlaybackNotification.value) prepareRestoredQueue()
    }

    private fun prepareRestoredQueue() {
        val mediaController = controller ?: return
        if (!isRestoredQueueUnprepared) return
        isRestoredQueueUnprepared = false
        if (mediaController.playbackState == Player.STATE_IDLE) mediaController.prepare()
    }

    /** Marks the queue known and publishes it, whether or not anything was restored. */
    private fun settleQueue(mediaController: MediaController) {
        isQueueSettled = true
        updateUiState(mediaController)
    }

    private fun currentDurationMsOrElse(fallback: Long): Long {
        val duration = controller?.duration ?: return fallback
        return if (duration == C.TIME_UNSET) fallback else duration
    }

    private fun startPositionPolling() {
        if (positionPollJob?.isActive == true) return
        positionPollJob = scope.launch {
            while (isActive) {
                controller?.let { mediaController ->
                    _playbackState.update { it.copy(positionMs = mediaController.currentPosition) }
                }
                delay(500.milliseconds)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollJob?.cancel()
        positionPollJob = null
    }

}

/** A list's last song this near its end counts as played out: the list was heard to the end. */
private const val LIST_END_SLACK_MS = 3_000L
