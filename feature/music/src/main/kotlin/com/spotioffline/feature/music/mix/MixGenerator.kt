package com.spotioffline.feature.music.mix

import com.spotioffline.core.model.Track
import kotlin.random.Random

/** A generated playlist. [seedArtists] name it; an empty list marks the Discover mix. */
data class Mix(val index: Int, val seedArtists: List<String>, val tracks: List<Track>) {
    val isDiscover: Boolean get() = seedArtists.isEmpty()
}

/**
 * Builds the home screen's mixes from the library and listening history, entirely on the device.
 *
 * Each Daily Mix starts from one artist the listener plays most, takes their songs, and fills up with songs
 * from the genres those songs belong to, by other artists - so a mix sounds like its seed without being only
 * that artist. Mixes are seeded by the date, so they stay the same all day and change the next.
 *
 * A Discover mix collects songs that have never been played. With no history at all, the artists with the
 * most songs stand in as seeds, so a new install still gets mixes.
 */
object MixGenerator {
    const val MIX_SIZE = 30
    const val MAX_DAILY_MIXES = 4

    /** How much of a mix its seed artist may fill; the rest comes from similar songs. */
    private const val SEED_SHARE = 0.4

    /** At least this many songs make a mix worth showing. */
    private const val MIN_MIX_SIZE = 8

    fun generate(
        library: List<Track>,
        mostPlayed: List<Track>,
        recentlyPlayed: List<Track>,
        daySeed: Long,
    ): List<Mix> {
        val songs = library.filterNot { it.isVideo }
        if (songs.size < MIN_MIX_SIZE) return emptyList()
        val random = Random(daySeed)

        val seeds = seedArtists(songs, mostPlayed, recentlyPlayed)
        val byArtist = songs.groupBy { it.artistId }
        val byGenre = songs.filter { it.genreId != null }.groupBy { it.genreId!! }

        val mixes = mutableListOf<Mix>()
        val usedSeeds = mutableSetOf<Long>()
        for (artistId in seeds) {
            if (mixes.size == MAX_DAILY_MIXES) break
            if (!usedSeeds.add(artistId)) continue
            val own = byArtist[artistId].orEmpty().shuffled(random)
            if (own.isEmpty()) continue
            val genres = own.mapNotNull { it.genreId }.toSet()
            val similar = genres.flatMap { byGenre[it].orEmpty() }
                .filter { it.artistId != artistId }
                .distinctBy { it.id }
                .shuffled(random)
            val ownCount = (MIX_SIZE * SEED_SHARE).toInt().coerceAtMost(own.size)
            val picked = (own.take(ownCount) + similar).distinctBy { it.id }.take(MIX_SIZE)
            // Too few similar songs: top up with more of the seed's own.
            val filled = (picked + own).distinctBy { it.id }.take(MIX_SIZE)
            if (filled.size < MIN_MIX_SIZE) continue
            val names = (listOf(own.first().artist) + similar.map { it.artist }).distinct().take(3)
            mixes += Mix(mixes.size + 1, names, filled.shuffled(random))
        }

        val played = (mostPlayed + recentlyPlayed).mapTo(HashSet()) { it.id }
        val unplayed = songs.filter { it.id !in played }.shuffled(random).take(MIX_SIZE)
        if (unplayed.size >= MIN_MIX_SIZE) mixes += Mix(mixes.size + 1, emptyList(), unplayed)
        return mixes
    }

    /** Artists ranked by how much they are listened to, falling back to how many songs they have. */
    internal fun seedArtists(songs: List<Track>, mostPlayed: List<Track>, recentlyPlayed: List<Track>): List<Long> {
        val score = HashMap<Long, Double>()
        // Earlier in each list means more played / more recent; weigh by position.
        mostPlayed.forEachIndexed { i, t -> score.merge(t.artistId, 2.0 / (1 + i * 0.2), Double::plus) }
        recentlyPlayed.forEachIndexed { i, t -> score.merge(t.artistId, 1.0 / (1 + i * 0.2), Double::plus) }
        val ranked = score.entries.sortedByDescending { it.value }.map { it.key }
        val bySize = songs.groupingBy { it.artistId }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        return (ranked + bySize).distinct()
    }
}
