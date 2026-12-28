package com.spotioffline.feature.music

import com.spotioffline.core.data.lyrics.LyricsEntry
import com.spotioffline.core.data.lyrics.LyricsUtils

/** What the lyrics screen shows for the playing song. */
sealed interface LyricsState {
    data object Loading : LyricsState
    data object None : LyricsState
    data class Plain(val text: String) : LyricsState
    data class Synced(val lines: List<LyricsEntry>) : LyricsState

    companion object {
        /** Synced when [raw] carries LRC timestamps, plain text otherwise. */
        fun of(raw: String): LyricsState {
            if (LyricsUtils.isLineSyncedLrc(raw)) {
                val lines = runCatching { LyricsUtils.parseLyrics(raw) }.getOrNull().orEmpty()
                if (lines.isNotEmpty()) return Synced(lines)
            }
            val text = LyricsUtils.displayLyricsText(raw).ifBlank { raw.trim() }
            return if (text.isBlank()) None else Plain(text)
        }
    }
}
