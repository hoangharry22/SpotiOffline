package com.spotioffline.feature.scanner

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.kyant.taglib.AudioPropertiesReadStyle
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.spotioffline.core.common.format.repairedTagText
import com.spotioffline.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume

/** The tags a song's editor shows and writes back. Blank means none: the tag is taken out of the file. */
data class EditableTags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val composer: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val discNumber: String = "",
    val lyrics: String = "",
)

/** What a song's file is, shown beside its tags: none of it is edited. */
data class AudioFileInfo(val sizeBytes: Long, val bitrateKbps: Int, val sampleRateHz: Int, val format: String)

/** A song's tags as its file holds them, and what the file is. */
class TagsOfFile(val tags: EditableTags, val info: AudioFileInfo)

/** A new front cover: the picture's bytes and their type, such as image/jpeg. */
class NewCover(val data: ByteArray, val mimeType: String)

/**
 * Reads and writes a song's own tags, through TagLib - the library the scan reads them with, so what is written is what
 * is read back.
 *
 * Writing is done on a copy: the file is copied aside, the copy tagged, and only a copy tagged whole goes back over the
 * file - so a failure part way, or the app closing, leaves the song as it was. Since Android 11 the app may change a file
 * only once the user allows it: [writeRequest] gives the request to show first.
 */
class TagEditor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: MediaScanner,
) {

    /** Whether [track]'s file can be edited at all: it must be a song Android knows, as only those can be asked for. */
    fun canEdit(track: Track): Boolean = !track.isVideo && track.mediaStoreId > 0

    suspend fun read(track: Track): TagsOfFile? = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(File(track.path), ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
                // TagLib takes the descriptor it is handed as its own and closes it: it is given duplicates.
                val map = TagLib.getMetadata(file.dup().detachFd(), readPictures = false)?.propertyMap.orEmpty()
                val audio = TagLib.getAudioProperties(file.dup().detachFd(), AudioPropertiesReadStyle.Fast)
                fun tag(vararg keys: String) =
                    keys.firstNotNullOfOrNull { map[it] }?.joinToString(if (keys.first() == "LYRICS") "\n" else "; ") { it.repairedTagText() }.orEmpty()
                TagsOfFile(
                    tags = EditableTags(
                        title = tag("TITLE").ifEmpty { track.title },
                        artist = tag("ARTIST"),
                        album = tag("ALBUM"),
                        composer = tag("COMPOSER"),
                        genre = tag("GENRE"),
                        year = tag("DATE"),
                        trackNumber = tag("TRACKNUMBER").substringBefore('/'),
                        discNumber = tag("DISCNUMBER").substringBefore('/'),
                        lyrics = tag("LYRICS", "UNSYNCEDLYRICS"),
                    ),
                    info = AudioFileInfo(
                        sizeBytes = File(track.path).length(),
                        bitrateKbps = audio?.bitrate ?: 0,
                        sampleRateHz = audio?.sampleRate ?: 0,
                        format = track.path.substringAfterLast('.', "").uppercase(),
                    ),
                )
            }
        }.getOrNull()
    }

    /** The request to show the user before [track] is written, on Android 11 and later; null where none is needed. */
    fun writeRequest(track: Track): IntentSender? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            MediaStore.createWriteRequest(context.contentResolver, listOf(uriOf(track))).intentSender
        } else {
            null
        }

    /**
     * Writes [tags] - and [cover], when there is a new one - into [track]'s file, keeping every other tag it has, then has
     * the library read the file again so the change shows in every list. Returns whether the file was written.
     */
    suspend fun write(track: Track, tags: EditableTags, cover: NewCover?): Boolean = withContext(Dispatchers.IO) {
        val extension = track.path.substringAfterLast('.', "tmp")
        val copy = File.createTempFile("tagging", ".$extension", context.cacheDir)
        try {
            File(track.path).inputStream().use { input -> copy.outputStream().use { input.copyTo(it) } }
            val written = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_WRITE).use { file ->
                val map = TagLib.getMetadata(file.dup().detachFd(), readPictures = false)?.propertyMap ?: HashMap()
                fun set(key: String, value: String) {
                    if (value.isBlank()) map.remove(key) else map[key] = arrayOf(value.trim())
                }
                set("TITLE", tags.title)
                set("ARTIST", tags.artist)
                set("ALBUM", tags.album)
                set("COMPOSER", tags.composer)
                set("GENRE", tags.genre)
                set("DATE", tags.year)
                set("TRACKNUMBER", tags.trackNumber)
                set("DISCNUMBER", tags.discNumber)
                map.remove("UNSYNCEDLYRICS")
                set("LYRICS", tags.lyrics)
                TagLib.savePropertyMap(file.dup().detachFd(), map) &&
                    (cover == null || TagLib.savePictures(file.dup().detachFd(), arrayOf(Picture(cover.data, "", "Front Cover", cover.mimeType))))
            }
            if (!written) return@withContext false
            // Only a copy tagged whole goes back over the song.
            context.contentResolver.openOutputStream(uriOf(track), "wt")?.use { out -> copy.inputStream().use { it.copyTo(out) } }
                ?: return@withContext false
            rescanFile(track.path)
            runCatching { scanner.refresh() }
            true
        } catch (e: Exception) {
            false
        } finally {
            copy.delete()
        }
    }

    private fun uriOf(track: Track): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, track.mediaStoreId)

    /** Has Android read [path] again, so what it tells the library is the file as it now is. */
    private suspend fun rescanFile(path: String) = suspendCancellableCoroutine { done ->
        MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ -> if (done.isActive) done.resume(Unit) }
    }
}
