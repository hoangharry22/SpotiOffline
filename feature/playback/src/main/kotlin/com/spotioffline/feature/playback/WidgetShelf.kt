package com.spotioffline.feature.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import com.spotioffline.core.data.LibraryContent
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.data.itemsOrNull
import com.spotioffline.core.model.PlaybackParent
import com.spotioffline.core.model.Track
import com.spotioffline.core.model.playbackParentOf
import com.spotioffline.core.model.toStorageKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** One cover in the widget's rows of lists: what it is called, its picture, and what a tap on it plays. */
internal data class WidgetTile(val label: String, val cover: Bitmap?, val target: String)

/** A Daily Mix as the widget offers it - kept here, as mixes are made only while the app's home screen is open. */
data class WidgetMix(val label: String, val coverUri: String?, val trackIds: List<Long>)

/**
 * What the large widget's rows of lists show: the lists played last, the latest first, then today's mixes to fill
 * the rows where too few have been played. Both are kept on disk, so a widget drawn with the app closed has them.
 */
@Singleton
class WidgetShelf @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: LibraryRepository,
) {
    private val prefs = context.getSharedPreferences("widget_shelf", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var building: Job? = null

    private fun recentKeys(): List<String> = prefs.getString(KEY_RECENT, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    /** Puts [parent] first among the lists played last - for the lists the library shows as lists of their own. */
    fun noteList(parent: PlaybackParent?) {
        val shown = parent is PlaybackParent.Album || parent is PlaybackParent.Artist || parent is PlaybackParent.Genre ||
            parent is PlaybackParent.Playlist || (parent is PlaybackParent.Folder && !parent.isVideo)
        if (!shown) return
        val key = parent!!.toStorageKey()
        val keys = (listOf(key) + recentKeys().filter { it != key }).take(MAX_RECENT)
        if (keys == recentKeys()) return
        prefs.edit().putString(KEY_RECENT, keys.joinToString("\n")).apply()
        refresh()
    }

    fun setMixes(mixes: List<WidgetMix>) {
        val json = JSONArray(mixes.map { JSONObject().put("label", it.label).put("cover", it.coverUri ?: "").put("ids", JSONArray(it.trackIds)) }).toString()
        if (json == prefs.getString(KEY_MIXES, null)) return
        prefs.edit().putString(KEY_MIXES, json).apply()
        refresh()
    }

    private fun mixes(): List<WidgetMix> = runCatching {
        val array = JSONArray(prefs.getString(KEY_MIXES, null) ?: return emptyList())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val ids = o.getJSONArray("ids")
            WidgetMix(o.getString("label"), o.getString("cover").ifEmpty { null }, (0 until ids.length()).map(ids::getLong))
        }
    }.getOrDefault(emptyList())

    /** The songs of the mix at [index], as it was when last handed over. */
    suspend fun mixTracks(index: Int): List<Track> {
        val ids = mixes().getOrNull(index)?.trackIds ?: return emptyList()
        val byId = repository.tracksByIds(ids).associateBy { it.id }
        return ids.mapNotNull(byId::get)
    }

    /** Works the rows out again, then draws the widget with them. */
    fun refresh() {
        building?.cancel()
        building = scope.launch {
            val tiles = ArrayList<WidgetTile>(TILES)
            for (key in recentKeys()) {
                if (tiles.size == TILES) break
                val parent = playbackParentOf(key) ?: continue
                val name = repository.collectionName(parent).first() ?: continue
                val tracks = repository.collectionTracks(parent).first { it !is LibraryContent.Loading }.itemsOrNull.orEmpty()
                if (tracks.isEmpty()) continue
                tiles += WidgetTile(name, tracks.asSequence().take(30).mapNotNull { it.coverArtUri }.firstOrNull()?.let(::thumbnail), "$TARGET_LIST$key")
            }
            mixes().forEachIndexed { i, mix ->
                if (tiles.size < TILES) tiles += WidgetTile(mix.label, mix.coverUri?.let(::thumbnail), "$TARGET_MIX$i")
            }
            PlaybackWidgets.tiles = tiles
            PlaybackWidgets.redraw(context)
        }
    }

    /** A small, opaque copy of a cover: the widget's whole picture travels to the launcher in one parcel. */
    private fun thumbnail(uri: String): Bitmap? = runCatching {
        val parsed = Uri.parse(uri)
        val bitmap = if (parsed.scheme == "file" || parsed.scheme == null) {
            val path = parsed.path ?: uri
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMB) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(parsed, Size(THUMB, THUMB), null)
        } else {
            context.contentResolver.openInputStream(parsed)?.use(BitmapFactory::decodeStream)
        } ?: return null
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        Bitmap.createScaledBitmap(square, THUMB, THUMB, true).copy(Bitmap.Config.RGB_565, false)
    }.getOrNull()

    companion object {
        const val TARGET_LIST = "list:"
        const val TARGET_MIX = "mix:"
        private const val KEY_RECENT = "recent"
        private const val KEY_MIXES = "mixes"
        private const val MAX_RECENT = 10
        private const val TILES = 10
        private const val THUMB = 112
    }
}

