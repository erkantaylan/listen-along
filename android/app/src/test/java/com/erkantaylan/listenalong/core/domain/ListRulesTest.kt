package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.PlaylistEntry
import com.erkantaylan.listenalong.core.model.foldText
import com.erkantaylan.listenalong.core.model.queryWords
import com.erkantaylan.listenalong.testing.local
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixtures of the web's song-sort.test.ts and playlist-filter.test.ts. */
class ListRulesTest {
    private data class S(val t: String, val n: Int? = null)

    private fun titles(list: List<String>, ascending: Boolean) = ListRules.sort(list, ascending) { it }

    @Test
    fun `folding treats i, ı, I and İ as one letter and drops Turkish accents`() {
        fun found(name: String, q: String) = ListRules.matches(foldText(name), queryWords(q))
        for ((name, q) in listOf("İSTANBUL" to "istanbul", "istanbul" to "İST", "ISPARTA" to "ısp", "Kırık" to "KIRIK", "Kırık" to "kirik", "DİYARBAKIR" to "diyarbakır")) {
            assertTrue("$name ~ $q", found(name, q))
        }
        assertTrue(found("Şarkılar", "sarki"))
        assertTrue(found("cogul gunes", "çoğul güneş"))
        assertEquals("cogus x", foldText("  ÇÖĞÜŞ  x "))
    }

    @Test
    fun `every word must match`() {
        val hay = foldText("Şarkı Lights İSTANBUL Sezen")
        assertTrue(ListRules.matches(hay, queryWords("sezen sarki")))
        assertTrue(ListRules.matches(hay, queryWords("ıstanbul")))
        assertFalse(ListRules.matches(hay, queryWords("sezen duman")))
        assertTrue(ListRules.matches(hay, queryWords("  ")))
    }

    @Test
    fun `sorts in the Turkish alphabet, numbers as numbers`() {
        val list = listOf("Zaman", "Çiçek", "Cam", "ırmak", "İstanbul", "Şarkı", "Su", "Song 10", "Song 9")
        assertEquals(listOf("Cam", "Çiçek", "ırmak", "İstanbul", "Song 9", "Song 10", "Su", "Şarkı", "Zaman"), titles(list, true))
        assertEquals("Zaman", titles(list, false).first())
        assertEquals(listOf("Track 007", "Track 8"), titles(listOf("Track 8", "Track 007"), true))
    }

    @Test
    fun `is stable in both directions and puts missing values last`() {
        val list = listOf(S("a", 5), S("b"), S("c", 5), S("d", 1), S("e", 0))
        assertEquals("dacbe", ListRules.sort(list, true) { it.n }.joinToString("") { it.t })
        assertEquals("acdbe", ListRules.sort(list, false) { it.n }.joinToString("") { it.t })
    }

    @Test
    fun `choosing the current key flips it, another starts in its own direction`() {
        val title = SortBy.Custom.choose(SortKey.TITLE)
        assertEquals(SortBy(SortKey.TITLE, true), title)
        assertEquals(SortBy(SortKey.TITLE, false), title.choose(SortKey.TITLE))
        assertEquals(SortBy(SortKey.DATE_ADDED, false), title.choose(SortKey.DATE_ADDED))
        assertEquals(SortBy.Custom, title.choose(SortKey.CUSTOM))
    }

    private val entries = listOf(
        PlaylistEntry(entryId = "1", libraryId = "a", title = "Yağmur - MFÖ", artist = "MFÖ", durationRaw = 200.0, addedBy = "Ayşe", addedAt = 30),
        PlaylistEntry(entryId = "2", libraryId = "b", title = "Cambodia - Kim Wilde", artist = "Kim Wilde", durationRaw = 100.0, addedBy = "Bora", addedAt = 10),
        PlaylistEntry(entryId = "3", libraryId = null, title = "From YouTube", artist = null, addedBy = "Ayşe"),
        PlaylistEntry(entryId = "4", libraryId = "c", title = "Ağlama - Duman", artist = "Duman", durationRaw = 150.0, addedBy = "Ayşe", addedAt = 20),
    )

    private fun order(by: SortBy) = ListRules.playlist(entries, by).joinToString("") { it.entryId }

    @Test
    fun `a playlist sorts by every key`() {
        assertEquals("1234", order(SortBy.Custom))
        assertEquals("4231", order(SortBy(SortKey.TITLE)))
        assertEquals("4213", order(SortBy(SortKey.ARTIST)))
        assertEquals("1342", order(SortBy(SortKey.ADDED_BY)))
        assertEquals("1423", order(SortBy(SortKey.DATE_ADDED)))
        assertEquals("2413", order(SortBy(SortKey.DATE_ADDED, true)))
        assertEquals("2413", order(SortBy(SortKey.TIME)))
    }

    @Test
    fun `a playlist is searched by title, artist and who added it`() {
        assertEquals(listOf("1"), ListRules.searchPlaylist(entries, "yagmur").map { it.entryId })
        assertEquals(listOf("4"), ListRules.searchPlaylist(entries, "duman ayse").map { it.entryId })
        assertEquals(listOf("1", "3", "4"), ListRules.searchPlaylist(entries, "ayşe").map { it.entryId })
    }

    @Test
    fun `playlists put pins first, then what was played, then the newest`() {
        fun p(id: String, name: String, created: Long, pin: Long? = null) =
            Playlist(id = id, name = name, createdAt = created, pinnedByMe = pin != null, pinnedAt = pin, canEdit = id != "x")
        val list = listOf(p("a", "Zebra", 1), p("b", "Anthem", 2), p("c", "Bolero", 3), p("x", "Theirs", 9), p("d", "Pin one", 4, 10), p("e", "Pin two", 5, 20))
        val played = mapOf("a" to 50L, "b" to 60L)
        assertEquals("edbaxc", ListRules.playlists(list, "", SortBy(SortKey.RECENTLY_PLAYED), played).joinToString("") { it.id })
        assertEquals("edbcxa", ListRules.playlists(list, "", SortBy(SortKey.NAME), played).joinToString("") { it.id })
        assertEquals("edxcba", ListRules.playlists(list, "", SortBy(SortKey.DATE_CREATED), played).joinToString("") { it.id })
        assertEquals("only editable ones", "edbac", ListRules.playlistsToAddTo(list, "", played).joinToString("") { it.id })
        assertEquals("b", ListRules.playlistsToAddTo(list, "ANT", played).joinToString("") { it.id })
    }

    @Test
    fun `downloads sort by date, title, artist and size`() {
        val list = listOf(local("1", "Beta", "Queen").copy(savedAt = 1, bytes = 30), local("2", "Alfa", "Abba").copy(savedAt = 3, bytes = 10), local("3", "Çok", "Queen").copy(savedAt = 2, bytes = 20))
        fun ids(by: SortBy, q: String = "") = ListRules.downloads(list, q, by).joinToString("") { it.songId }
        assertEquals("231", ids(SortBy(SortKey.DATE_ADDED)))
        assertEquals("213", ids(SortBy(SortKey.TITLE)))
        assertEquals("213", ids(SortBy(SortKey.ARTIST)))
        assertEquals("132", ids(SortBy(SortKey.SIZE)))
        assertEquals("3", ids(SortBy(SortKey.TITLE), "cok"))
    }
}
