package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.foldText
import com.erkantaylan.listenalong.core.model.queryWords

/**
 * Ranking names against a query, a port of the web's rankArtists and
 * rankPlaylists (frontend/src/features/search/search-rules.ts, same fixtures).
 * Songs are ranked by the server (`sort=relevance`); [rankSongs] does the same
 * for what is on the phone.
 */
object SearchRules {
    private val NOT_A_WORD = Regex("[^\\p{L}\\p{N}]+")

    /** 0 the name, 1 starts with it, 2 every word starts a word of it, 3 contains every word, else -1. */
    private fun nameTier(name: String, query: String): Int {
        val q = foldText(query)
        val n = foldText(name)
        if (n == q) return 0
        if (n.startsWith(q)) return 1
        val parts = n.split(NOT_A_WORD).filter { it.isNotEmpty() }
        val words = queryWords(query)
        if (words.all { w -> parts.any { it.startsWith(w) } }) return 2
        return if (words.all { it in n }) 3 else -1
    }

    fun rankArtists(artists: List<Artist>, query: String, limit: Int = Int.MAX_VALUE): List<Artist> {
        if (foldText(query).isEmpty()) return emptyList()
        return artists.map { it to nameTier(it.name, query) }.filter { it.second >= 0 }
            .sortedWith(
                compareBy<Pair<Artist, Int>> { it.second }.thenByDescending { it.first.count }
                    .then { a, b -> TextOrder.compare(a.first.name, b.first.name) },
            )
            .take(limit).map { it.first }
    }

    /** By name or owner, the best name first, then pinned, then A-Z. */
    fun rankPlaylists(playlists: List<Playlist>, query: String, limit: Int = Int.MAX_VALUE): List<Playlist> {
        if (foldText(query).isEmpty()) return emptyList()
        return ListRules.search(playlists, query) { "${it.name.orEmpty()} ${it.ownerName.orEmpty()}" }
            .map { it to nameTier(it.name.orEmpty(), query).let { t -> if (t < 0) 4 else t } }
            .sortedWith(
                compareBy<Pair<Playlist, Int>> { it.second }.thenByDescending { it.first.pinnedByMe }
                    .then { a, b -> TextOrder.compare(a.first.name.orEmpty(), b.first.name.orEmpty()) },
            )
            .take(limit).map { it.first }
    }

    /** Songs on the phone, in the order the server would give them: title, then artist, then any word. */
    fun rankSongs(songs: List<Song>, query: String): List<Song> {
        if (foldText(query).isEmpty()) return emptyList()
        fun tier(s: Song): Int {
            val title = nameTier(s.title, query)
            val artist = nameTier(s.artist, query)
            return when {
                title == 0 -> 0
                artist == 0 -> 1
                title == 1 -> 2
                artist == 1 -> 3
                title == 2 || artist == 2 -> 4
                else -> 5
            }
        }
        return ListRules.searchSongs(songs, query).map { it to tier(it) }
            .sortedWith(compareBy<Pair<Song, Int>> { it.second }.then { a, b -> TextOrder.compare(a.first.title, b.first.title) })
            .map { it.first }
    }
}
