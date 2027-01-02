package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.PlaylistEntry
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.foldText
import com.erkantaylan.listenalong.core.model.queryWords
import com.erkantaylan.listenalong.core.storage.LocalSong
import java.text.Collator
import java.util.Locale

/*
 * Searching and sorting a loaded list, the same on every screen and the same
 * as on the web (frontend/src/shared/song-sort.ts; the tests use its
 * fixtures). Pure.
 */

/** What a list can be sorted by. [CUSTOM] is the list's own order and has no direction. */
enum class SortKey(val wire: String, val label: String, val startsAscending: Boolean = true) {
    CUSTOM("custom", "Custom order"),
    TITLE("title", "Title"),
    ARTIST("artist", "Artist"),
    ADDED_BY("addedBy", "Added by"),
    DATE_ADDED("addedAt", "Date added", startsAscending = false),
    TIME("duration", "Time"),
    NAME("name", "Name"),
    MOST_SONGS("count", "Most songs", startsAscending = false),
    RECENTLY_PLAYED("recent", "Recently played", startsAscending = false),
    DATE_CREATED("created", "Date created", startsAscending = false),
    SIZE("size", "Size", startsAscending = false),
    ;

    companion object {
        fun of(wire: String?): SortKey? = entries.firstOrNull { it.wire == wire }
    }
}

data class SortBy(val key: SortKey, val ascending: Boolean = key.startsAscending) {
    /** The sort menu: another key starts in its own direction, the current one flips. */
    fun choose(next: SortKey): SortBy = when {
        next == SortKey.CUSTOM -> Custom
        next == key -> copy(ascending = !ascending)
        else -> SortBy(next)
    }

    companion object {
        val Custom = SortBy(SortKey.CUSTOM)
    }
}

/**
 * Names and titles in the Turkish alphabet, numbers as numbers ("Song 9"
 * before "Song 10"), case and accents aside: the web's
 * `Intl.Collator('tr', { sensitivity: 'base', numeric: true })`.
 */
object TextOrder : Comparator<String> {
    private val collator = Collator.getInstance(Locale.forLanguageTag("tr")).apply { strength = Collator.PRIMARY }
    private val parts = Regex("\\d+|\\D+")

    @Synchronized
    override fun compare(a: String, b: String): Int {
        val x = a.trim()
        val y = b.trim()
        if (x.none { it.isDigit() } || y.none { it.isDigit() }) return collator.compare(x, y)
        val left = parts.findAll(x).map { it.value }.toList()
        val right = parts.findAll(y).map { it.value }.toList()
        for (i in 0 until minOf(left.size, right.size)) {
            val (l, r) = left[i] to right[i]
            val c = if (l[0].isDigit() && r[0].isDigit()) {
                l.trimStart('0').let { m -> r.trimStart('0').let { n -> compareValuesBy(m, n, { it.length }, { it }) } }
            } else collator.compare(l, r)
            if (c != 0) return c
        }
        return left.size - right.size
    }
}

object ListRules {
    /** Every word must be in the (already folded) text. */
    fun matches(folded: String, words: List<String>): Boolean = words.all { it in folded }

    /** The items whose text holds every word of [query], in order; all of them for a blank query. */
    fun <T> search(list: List<T>, query: String, text: (T) -> String): List<T> {
        val words = queryWords(query)
        return if (words.isEmpty()) list else list.filter { matches(foldText(text(it)), words) }
    }

    /**
     * [list] sorted by [value] (text or a number), stable in both directions;
     * items with no value (null, blank, 0) are last either way.
     */
    fun <T> sort(list: List<T>, ascending: Boolean, value: (T) -> Comparable<*>?): List<T> {
        class Row(val item: T, val at: Int, val value: Comparable<*>?)
        fun missing(v: Comparable<*>?) = v == null || (v is String && v.isBlank()) || (v is Number && v.toDouble() <= 0.0)
        val sign = if (ascending) 1 else -1
        return list.mapIndexed { i, item -> Row(item, i, value(item).takeUnless(::missing)) }
            .sortedWith { a, b ->
                when {
                    a.value == null && b.value == null -> a.at - b.at
                    a.value == null -> 1
                    b.value == null -> -1
                    else -> {
                        val c = if (a.value is Number && b.value is Number) a.value.toDouble().compareTo(b.value.toDouble())
                                else TextOrder.compare(a.value.toString(), b.value.toString())
                        if (c != 0) sign * c else a.at - b.at
                    }
                }
            }
            .map { it.item }
    }

    val PLAYLIST_SORTS = listOf(SortKey.CUSTOM, SortKey.TITLE, SortKey.ARTIST, SortKey.ADDED_BY, SortKey.DATE_ADDED, SortKey.TIME)

    fun playlist(entries: List<PlaylistEntry>, by: SortBy): List<PlaylistEntry> = when (by.key) {
        SortKey.TITLE -> sort(entries, by.ascending) { it.cleanTitle }
        SortKey.ARTIST -> sort(entries, by.ascending) { it.artist?.takeIf { a -> a != "Unknown" } }
        SortKey.ADDED_BY -> sort(entries, by.ascending) { it.addedBy }
        SortKey.DATE_ADDED -> sort(entries, by.ascending) { it.addedAt }
        SortKey.TIME -> sort(entries, by.ascending) { it.durationRaw }
        else -> entries
    }

    fun searchPlaylist(entries: List<PlaylistEntry>, query: String): List<PlaylistEntry> =
        search(entries, query) { "${it.cleanTitle} ${it.artist.orEmpty()} ${it.addedBy.orEmpty()}" }

    fun songs(songs: List<Song>, by: SortBy): List<Song> = when (by.key) {
        SortKey.TITLE -> sort(songs, by.ascending) { it.title }
        SortKey.ARTIST -> sort(songs, by.ascending) { it.artist.takeIf { a -> a != "Unknown" } }
        SortKey.TIME -> sort(songs, by.ascending) { it.durationRaw }
        else -> songs
    }

    fun searchSongs(songs: List<Song>, query: String): List<Song> = search(songs, query) { "${it.title} ${it.artist} ${it.album.orEmpty()}" }

    val DOWNLOAD_SORTS = listOf(SortKey.DATE_ADDED, SortKey.TITLE, SortKey.ARTIST, SortKey.SIZE)

    fun downloads(songs: Collection<LocalSong>, query: String, by: SortBy): List<LocalSong> {
        val found = search(songs.toList(), query) { "${it.title} ${it.artist} ${it.displayName}" }
        return when (by.key) {
            SortKey.TITLE -> sort(found, by.ascending) { it.title.ifBlank { it.displayName } }
            SortKey.ARTIST -> sort(sort(found, true) { it.title }, by.ascending) { it.artist }
            SortKey.SIZE -> sort(found, by.ascending) { it.bytes }
            else -> sort(found, by.ascending) { it.savedAt }
        }
    }

    val PLAYLISTS_SORTS = listOf(SortKey.RECENTLY_PLAYED, SortKey.DATE_CREATED, SortKey.NAME)

    /** The playlists list: pinned first (the last pinned on top), then by [by]; never played ones by date created. */
    fun playlists(list: List<Playlist>, query: String, by: SortBy, playedAt: Map<String, Long>): List<Playlist> {
        val found = search(list, query) { "${it.displayName} ${it.ownerName.orEmpty()}" }
        val (pinned, rest) = found.partition { it.pinnedByMe }
        val byDate = sort(rest, ascending = false) { it.createdAt }
        val sorted = when (by.key) {
            SortKey.NAME -> sort(rest, by.ascending) { it.displayName }
            SortKey.DATE_CREATED -> sort(rest, by.ascending) { it.createdAt }
            else -> sort(byDate, by.ascending) { playedAt[it.id] }
        }
        return pinned.sortedByDescending { it.pinnedAt ?: 0 } + sorted
    }

    /** "Add to playlist": pinned, then recently played, then by name. */
    fun playlistsToAddTo(list: List<Playlist>, query: String, playedAt: Map<String, Long>): List<Playlist> {
        val found = search(list.filter { it.editable }, query) { it.displayName }
        val (pinned, rest) = found.partition { it.pinnedByMe }
        return pinned.sortedByDescending { it.pinnedAt ?: 0 } +
            sort(sort(rest, true) { it.displayName }, ascending = false) { playedAt[it.id] }
    }
}
