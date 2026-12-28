package com.spotioffline.feature.scanner

import android.os.ParcelFileDescriptor
import com.kyant.taglib.TagLib
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds a song's lyrics on the device: a `.lrc` file of the same name beside it first, as most lyric
 * downloaders save them, then the lyrics written into the file's own tags. Returns the raw text, synced
 * (LRC) or plain, or null when the song has none.
 */
@Singleton
class LyricsReader @Inject constructor() {

    suspend fun read(path: String): String? = withContext(Dispatchers.IO) {
        sidecar(path) ?: embedded(path)
    }

    private fun sidecar(path: String): String? {
        val audio = File(path)
        val base = audio.nameWithoutExtension
        val dir = audio.parentFile ?: return null
        return listOf("$base.lrc", "$base.LRC", "$base.txt")
            .map { File(dir, it) }
            .firstOrNull { it.isFile && it.canRead() }
            ?.let { runCatching { it.readText() }.getOrNull() }
            ?.removePrefix("\uFEFF")
            ?.takeIf { it.isNotBlank() }
    }

    private fun embedded(path: String): String? = runCatching {
        ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
            // TagLib takes ownership of the descriptor it is given: hand it a duplicate.
            val tags = TagLib.getMetadata(file.dup().detachFd(), readPictures = false)?.propertyMap.orEmpty()
            (tags["LYRICS"] ?: tags["UNSYNCEDLYRICS"] ?: tags["SYNCEDLYRICS"])?.joinToString("\n")
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
