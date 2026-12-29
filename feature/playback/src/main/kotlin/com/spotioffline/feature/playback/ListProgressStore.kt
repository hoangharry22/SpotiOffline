package com.spotioffline.feature.playback

import android.content.Context
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.model.toStorageKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where a list was left part way: its queue as the player held it, the order it played in, and the song and moment it
 * stopped at - so the list can be taken up again just there after another was played.
 */
data class ListProgress(
    /** The queue's songs, in the player's own order. */
    val trackIds: List<Long>,
    /** The indices of [trackIds] in the order they play when shuffled. */
    val shuffleOrder: List<Int>,
    val shuffled: Boolean,
    /** The index in [trackIds] of the song left part way. */
    val currentIndex: Int,
    val positionMs: Long,
    val savedAtMs: Long,
) {
    val currentTrackId: Long get() = trackIds[currentIndex]
}

/**
 * Keeps a [ListProgress] for each of the last [KEPT] lists left part way, by the list. A few kilobytes in all, in the
 * app's own preferences.
 */
@Singleton
class ListProgressStore @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences("list_progress", Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(prefs.all.mapNotNull { (key, value) -> (value as? String)?.let(::decode)?.let { key to it } }.toMap())

    /** Every list's progress, by its parent's storage key. */
    val all: StateFlow<Map<String, ListProgress>> = _all.asStateFlow()

    fun get(parent: PlaybackParent): ListProgress? = _all.value[parent.toStorageKey()]

    fun put(parent: PlaybackParent, progress: ListProgress) {
        val key = parent.toStorageKey()
        if (_all.value[key]?.copy(savedAtMs = 0) == progress.copy(savedAtMs = 0)) return
        val kept = (_all.value + (key to progress)).entries.sortedByDescending { it.value.savedAtMs }.take(KEPT).associate { it.key to it.value }
        val editor = prefs.edit()
        (_all.value.keys - kept.keys).forEach(editor::remove)
        editor.putString(key, encode(progress)).apply()
        _all.value = kept
    }

    fun remove(parent: PlaybackParent) {
        val key = parent.toStorageKey()
        if (key !in _all.value) return
        prefs.edit().remove(key).apply()
        _all.value = _all.value - key
    }

    private fun encode(p: ListProgress): String = JSONObject()
        .put("ids", JSONArray(p.trackIds))
        .put("order", JSONArray(p.shuffleOrder))
        .put("shuffled", p.shuffled)
        .put("current", p.currentIndex)
        .put("position", p.positionMs)
        .put("saved", p.savedAtMs)
        .toString()

    private fun decode(text: String): ListProgress? = runCatching {
        val o = JSONObject(text)
        val ids = o.getJSONArray("ids").let { a -> List(a.length()) { a.getLong(it) } }
        val order = o.getJSONArray("order").let { a -> List(a.length()) { a.getInt(it) } }
        ListProgress(ids, order, o.getBoolean("shuffled"), o.getInt("current"), o.getLong("position"), o.getLong("saved"))
            .takeIf { it.currentIndex in ids.indices && order.size == ids.size }
    }.getOrNull()

    private companion object {
        const val KEPT = 20
    }
}
