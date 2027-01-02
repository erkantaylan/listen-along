package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.nameKey

/** Artists: the shelf, and which artists a song's credit names (DESIGN.md 5.1 "Artist links"). Pure. */
object ArtistRules {
    const val SHELF = 20

    private val SEPARATORS = Regex("\\s*[,;]\\s*|\\s+/\\s+|\\s+&\\s+|\\s+(?:feat|ft)\\.?\\s+|\\s+x\\s+", RegexOption.IGNORE_CASE)

    /** Home's shelf: most songs first; one-song artists only when nobody has more. */
    fun shelf(artists: List<Artist>, limit: Int = SHELF): List<Artist> {
        val rich = artists.filter { it.count >= 2 }
        return rich.ifEmpty { artists }.sortedByDescending { it.count }.take(limit)
    }

    fun sorted(artists: List<Artist>, by: SortBy): List<Artist> = when (by.key) {
        SortKey.MOST_SONGS -> ListRules.sort(ListRules.sort(artists, true) { it.name }, by.ascending) { it.count }
        else -> ListRules.sort(artists, by.ascending) { it.name }
    }

    /**
     * The artists a credit names, in its order. The whole credit first ("Earth,
     * Wind & Fire" is one band and is not split), then each part; a part that is
     * nobody's name is left out.
     */
    fun named(credit: String?, byName: Map<String, Artist>): List<Artist> {
        if (credit.isNullOrBlank() || credit == "Unknown") return emptyList()
        byName[nameKey(credit)]?.let { return listOf(it) }
        return credit.split(SEPARATORS).mapNotNull { part -> nameKey(part).takeIf { it.isNotEmpty() }?.let(byName::get) }.distinctBy { it.key }
    }

    /** The lookup [named] takes: folded names, and the server's keys (which drop a channel's " - Topic"). */
    fun index(artists: List<Artist>): Map<String, Artist> = buildMap {
        artists.forEach { a ->
            putIfAbsent(nameKey(a.name), a)
            putIfAbsent(a.key, a)
        }
    }
}
