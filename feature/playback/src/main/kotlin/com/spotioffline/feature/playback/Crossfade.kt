package com.spotioffline.feature.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TICK_MS = 50L

/** How often the hand-over is checked and its short blend stepped: fine enough that the blend sounds smooth. */
private const val HANDOVER_TICK_MS = 15L

/** How far apart the two players may be, in song time, and still blend without an audible echo or gap. */
private const val IN_STEP_MS = 30L

/** How long the session's player blends in over the helper once they are in step. */
private const val BLEND_MS = 250L

/**
 * A first guess at how long the session's player takes to seek and start sounding: on a phone it stands still about a
 * third of a second after a seek, and is half a second behind where it was sent all told.
 */
private const val FIRST_LEAD_MS = 450L

/** At most this many seeks to get in step; past them the blend goes ahead anyway. */
private const val MAX_SEEKS = 6

/** However the seeking goes, the blend starts this long after the hand-over began, so the player is never left silent. */
private const val HANDOVER_LIMIT_MS = 2000L

/**
 * Fades each song into the next as it ends by itself, over [fadeMs] - none while that is 0.
 *
 * ArchiveTune swaps a second player into the session for this; here the session's [player] stays the one player everything
 * follows - the history, the resume positions, the equalizer, the notification. A short-lived helper from [newHelper] plays
 * the next song's opening while [player] fades out; once [player] has moved on to that song by itself, it is moved to where
 * the helper got to, and takes over from it. Pausing, seeking or skipping during a fade calls it off.
 *
 * [onFade] is how loud [player] plays against its level, 1 outside a fade; [levelOf] the level of a song from its tracks - see
 * [levelledVolume]. [canFade] says whether the song now playing may fade into the next at all: not while it repeats, nor where
 * playback is to stop at its end.
 */
/**
 * A player's position as of now. While it plays music alone a player reads where its sound is only about four times a
 * second and reports that same value in between, so a reading can be a quarter second stale - and two players are
 * stale by different amounts. Each new value is taken as true when it first appears, and carried forward by the clock.
 */
internal class PlayheadClock {
    private var value = -1L
    private var changedAtMs = 0L

    /** How many new values have appeared since [reset], and whether the last one kept pace with the clock. */
    var changes = 0
        private set
    var isSteady = false
        private set

    fun reset() {
        value = -1L
        changes = 0
        isSteady = false
    }

    /** Takes a reading [positionMs] made at [nowMs]; returns where the player is now. */
    fun read(positionMs: Long, nowMs: Long): Long {
        if (positionMs != value) {
            if (value >= 0) isSteady = abs((positionMs - value) - (nowMs - changedAtMs)) <= STEADY_SLACK_MS
            value = positionMs
            changedAtMs = nowMs
            changes++
        }
        return value + (nowMs - changedAtMs)
    }

    private companion object {
        /** Readings are looked at every [HANDOVER_TICK_MS] or so, so a new value is noticed up to that late. */
        const val STEADY_SLACK_MS = 40L
    }
}

@OptIn(UnstableApi::class)
internal class Crossfade(
    private val scope: CoroutineScope,
    private val player: ExoPlayer,
    private val newHelper: () -> ExoPlayer,
    private val fadeMs: () -> Long,
    private val canFade: () -> Boolean,
    private val levelOf: (Tracks) -> Float,
    private val onFade: (Float) -> Unit,
) {
    private class Fade(val helper: ExoPlayer, val toIndex: Int, val startMs: Long, val lengthMs: Long) {
        var helperLevel = 1f

        /** Whether [player] has reached the song the helper plays, and is catching up with it. */
        var isHandingOver = false

        /** How far ahead of the helper [player] is sent, to make up for the time a seek takes. Learnt from each try. */
        var leadMs = FIRST_LEAD_MS
        var seeks = 0
        var handOverStartMs = 0L

        /** Where each player is; [player]'s starts over at each seek, as just after one it stands still a moment. */
        val helperClock = PlayheadClock()
        val playerClock = PlayheadClock()

        /** When the blend from the helper to [player] began; 0 before it has. */
        var blendStartMs = 0L
    }

    private var fade: Fade? = null

    /** The lead that brought the last hand-over in step, to start the next from. */
    private var learntLeadMs = FIRST_LEAD_MS
    private var ticking: Job? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val current = fade ?: return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && player.currentMediaItemIndex == current.toIndex) {
                // Silent until it is where the helper is - seeking a file on the device takes a moment, the helper plays on,
                // so it is sent a little ahead of the helper, and sent again until the two are in step.
                current.isHandingOver = true
                current.handOverStartMs = SystemClock.elapsedRealtime()
                current.leadMs = learntLeadMs
                onFade(0f)
                current.helper.volume = current.helperLevel
                seekAhead(current)
                // From here the helper is read every few milliseconds: start its clock over, to catch its next value
                // as it appears rather than up to a fade tick late.
                current.helperClock.reset()
            } else {
                cancel()
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            // The fade's own seek, as it hands over, is the only one it lets pass.
            if (reason == Player.DISCONTINUITY_REASON_SEEK && fade?.isHandingOver != true) cancel()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) cancel()
        }
    }

    fun attach() {
        player.addListener(listener)
        ticking = scope.launch {
            while (isActive) {
                tick()
                delay((if (fade?.isHandingOver == true) HANDOVER_TICK_MS else TICK_MS).milliseconds)
            }
        }
    }

    fun detach() {
        ticking?.cancel()
        player.removeListener(listener)
        cancel()
    }

    private fun tick() {
        val current = fade
        // The helper's clock is kept from its start, so it is settled when the hand-over needs it.
        current?.let { it.helperClock.read(it.helper.currentPosition, SystemClock.elapsedRealtime()) }
        if (current == null) {
            startIfDue()
            return
        }
        if (current.isHandingOver) {
            handOver(current)
            return
        }
        val progress = ((SystemClock.elapsedRealtime() - current.startMs).toFloat() / current.lengthMs).coerceIn(0f, 1f)
        onFade(cos(progress * PI / 2).toFloat())
        current.helper.volume = current.helperLevel * sin(progress * PI / 2).toFloat()
    }

    private fun startIfDue() {
        val lengthMs = fadeMs()
        if (lengthMs <= 0 || !player.isPlaying || !player.hasNextMediaItem() || !canFade()) return
        val duration = player.duration
        if (duration == C.TIME_UNSET || duration < lengthMs * 2) return
        val remaining = duration - player.currentPosition
        if (remaining !in 1..lengthMs) return

        val toIndex = player.nextMediaItemIndex
        val helper = newHelper()
        val started = Fade(helper, toIndex, SystemClock.elapsedRealtime(), remaining)
        helper.addListener(
            object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    started.helperLevel = levelOf(tracks)
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (fade === started) cancel()
                }
            },
        )
        helper.volume = 0f
        helper.setMediaItem(player.getMediaItemAt(toIndex))
        helper.playbackParameters = player.playbackParameters
        helper.prepare()
        helper.play()
        fade = started
    }

    private fun seekAhead(current: Fade) {
        current.seeks++
        current.playerClock.reset()
        val now = SystemClock.elapsedRealtime()
        player.seekTo(current.helperClock.read(current.helper.currentPosition, now) + current.leadMs)
    }

    /**
     * Brings [player] into step with the helper, then blends it in over [BLEND_MS] - rather than cutting straight from one
     * to the other, which drops or repeats whatever the two are apart by: a hitch, then a moment heard twice.
     */
    private fun handOver(current: Fade) {
        val now = SystemClock.elapsedRealtime()
        if (current.blendStartMs > 0L) {
            val progress = ((now - current.blendStartMs).toFloat() / BLEND_MS).coerceIn(0f, 1f)
            onFade(sin(progress * PI / 2).toFloat())
            current.helper.volume = current.helperLevel * cos(progress * PI / 2).toFloat()
            if (progress >= 1f) finish(current)
            return
        }
        if (now - current.handOverStartMs > HANDOVER_LIMIT_MS) {
            current.blendStartMs = now
            return
        }
        val helperAt = current.helperClock.read(current.helper.currentPosition, now)
        if (player.playbackState != Player.STATE_READY || !player.isPlaying) {
            current.playerClock.reset()
            return
        }
        // Once [player] has moved on a few times since its seek, at the pace of the clock, its clock is settled.
        val playerAt = current.playerClock.read(player.currentPosition, now)
        if (current.playerClock.changes < 5 || !current.playerClock.isSteady || current.helperClock.changes < 3) return
        val apartMs = helperAt - playerAt
        if (abs(apartMs) <= IN_STEP_MS || current.seeks >= MAX_SEEKS) {
            if (abs(apartMs) <= IN_STEP_MS) learntLeadMs = current.leadMs + apartMs
            current.blendStartMs = now
            return
        }
        // Behind by apartMs: next time send it that much further ahead (or less far, when ahead).
        current.leadMs = (current.leadMs + apartMs).coerceIn(0L, 1500L)
        seekAhead(current)
    }

    private fun finish(current: Fade) {
        fade = null
        current.helper.release()
        onFade(1f)
    }

    /** Calls a fade off: the helper gone, [player] as loud as ever. */
    private fun cancel() {
        val current = fade ?: return
        fade = null
        current.helper.release()
        onFade(1f)
    }
}
