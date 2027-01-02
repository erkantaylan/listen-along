package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.foldText

/** An album made from the songs that name it. There are no track numbers, so [songs] are by title. */
data class Album(val key: String, val name: String, val artist: String, val coverYoutubeId: String?, val songs: List<Song>) {
    val count: Int get() = songs.size
}

/** Albums out of the library's songs (DESIGN.md 9.7). Pure; the web groups the same way, with the same key. */
object AlbumRules {
    /** Fewer albums than this: no Albums chip, tile or menu item (most uploads name no album). */
    const val MIN_ALBUMS = 3
    private const val MIN_SONGS = 2
    private val FEATURING = Regex("\\s+(?:feat|ft)\\.?\\s+", RegexOption.IGNORE_CASE)

    private fun firstArtist(credit: String): String = credit.split(",").first().split(FEATURING).first().trim()

    /** The album a song belongs to, or null when it names none. */
    fun keyOf(song: Song): String? {
        val album = foldText(song.album)
        return if (album.isEmpty()) null else "$album|${foldText(firstArtist(song.artist))}"
    }

    /** Albums of two songs or more, by name. */
    fun group(songs: List<Song>): List<Album> = songs.groupBy(::keyOf).mapNotNull { (key, list) ->
        if (key == null || list.size < MIN_SONGS) return@mapNotNull null
        val name = list.groupingBy { it.album!!.trim() }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
        Album(
            key = key, name = name,
            artist = firstArtist(list.first().artist).takeIf { it != "Unknown" }.orEmpty(),
            coverYoutubeId = list.firstNotNullOfOrNull { it.youtubeId },
            songs = ListRules.sort(list, true) { it.title },
        )
    }.let { albums -> ListRules.sort(albums, true) { it.name } }

    fun sorted(albums: List<Album>, query: String, by: SortBy): List<Album> {
        val found = ListRules.search(albums, query) { "${it.name} ${it.artist}" }
        return when (by.key) {
            SortKey.ARTIST -> ListRules.sort(found, by.ascending) { it.artist }
            SortKey.MOST_SONGS -> ListRules.sort(found, by.ascending) { it.count }
            else -> ListRules.sort(found, by.ascending) { it.name }
        }
    }
}
