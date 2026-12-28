package com.spotioffline.feature.music.mix

import com.spotioffline.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixGeneratorTest {

    private fun track(id: Long, artistId: Long, genreId: Long?, isVideo: Boolean = false) = Track(
        id = id, mediaStoreId = id, title = "t$id", artist = "artist$artistId", artistId = artistId,
        album = "album", albumId = 1, genre = genreId?.let { "g$it" }, genreId = genreId,
        path = "/m/$id.mp3", folderPath = "/m", durationMs = 1000, trackNumber = null, discNumber = null,
        year = null, dateAddedSeconds = 0, coverArtUri = null, isManuallyScanned = false, isVideo = isVideo,
    )

    // Artists 1..5, 12 songs each; artists 1-2 share genre 10, 3-5 share genre 20.
    private val library = (1L..5L).flatMap { artist ->
        (0 until 12).map { n -> track(artist * 100 + n, artist, if (artist <= 2) 10 else 20) }
    }

    @Test
    fun `too small a library makes no mixes`() {
        assertTrue(MixGenerator.generate(library.take(5), emptyList(), emptyList(), 1).isEmpty())
    }

    @Test
    fun `most played artist seeds the first mix`() {
        val played = library.filter { it.artistId == 4L }.take(3)
        val mixes = MixGenerator.generate(library, played, emptyList(), 1)
        assertEquals("artist4", mixes.first().seedArtists.first())
    }

    @Test
    fun `a mix stays within its seed's genres and has no duplicates`() {
        val played = library.filter { it.artistId == 1L }.take(2)
        val mix = MixGenerator.generate(library, played, emptyList(), 7).first()
        assertTrue(mix.tracks.all { it.genreId == 10L })
        assertEquals(mix.tracks.size, mix.tracks.distinctBy { it.id }.size)
        assertTrue(mix.tracks.any { it.artistId == 2L })
    }

    @Test
    fun `same day gives the same mixes, another day may differ`() {
        val a = MixGenerator.generate(library, emptyList(), emptyList(), 42)
        val b = MixGenerator.generate(library, emptyList(), emptyList(), 42)
        assertEquals(a, b)
    }

    @Test
    fun `discover mix holds only unplayed songs`() {
        val played = library.take(20)
        val discover = MixGenerator.generate(library, played, emptyList(), 3).last()
        assertTrue(discover.isDiscover)
        val playedIds = played.map { it.id }.toSet()
        assertTrue(discover.tracks.none { it.id in playedIds })
    }

    @Test
    fun `videos never enter a mix`() {
        val withVideos = library + (1L..20L).map { track(9000 + it, 1, 10, isVideo = true) }
        val mixes = MixGenerator.generate(withVideos, emptyList(), emptyList(), 5)
        assertTrue(mixes.flatMap { it.tracks }.none { it.isVideo })
    }

    @Test
    fun `no more than the daily limit plus discover`() {
        val mixes = MixGenerator.generate(library, emptyList(), emptyList(), 9)
        assertTrue(mixes.count { !it.isDiscover } <= MixGenerator.MAX_DAILY_MIXES)
    }
}
