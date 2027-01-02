package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistAlbumRulesTest {
    private val artists = listOf(
        Artist("raye", "RAYE", 4), Artist("070shake", "070 Shake", 1), Artist("earthwindfire", "Earth, Wind & Fire", 7),
        Artist("barismanco", "Barış Manço", 12), Artist("duman", "Duman", 3), Artist("xzibit", "Xzibit", 2),
    )
    private val byName = ArtistRules.index(artists)
    private fun keys(credit: String?) = ArtistRules.named(credit, byName).map { it.key }

    @Test
    fun `a credit names each of its artists, in order`() {
        assertEquals(listOf("raye", "070shake"), keys("RAYE, 070 Shake"))
        assertEquals(listOf("duman", "barismanco"), keys("Duman & barış manço"))
        assertEquals(listOf("duman", "raye"), keys("Duman feat. RAYE"))
        assertEquals(listOf("duman", "raye"), keys("Duman x RAYE"))
        assertEquals("an x inside a word does not split", listOf("xzibit"), keys("Xzibit"))
    }

    @Test
    fun `a band with a comma in its name is one artist`() {
        assertEquals(listOf("earthwindfire"), keys("Earth, Wind & Fire"))
    }

    @Test
    fun `nobody known, nobody named`() {
        assertTrue(keys("Somebody Else").isEmpty())
        assertTrue(keys("Unknown").isEmpty())
        assertTrue(keys(null).isEmpty())
        assertEquals("the part that is known still links", listOf("duman"), keys("Duman & Somebody"))
    }

    @Test
    fun `the shelf leaves one-song artists out unless nobody has more`() {
        assertEquals("barismanco", ArtistRules.shelf(artists).first().key)
        assertTrue(ArtistRules.shelf(artists).none { it.count == 1 })
        assertEquals(1, ArtistRules.shelf(listOf(Artist("a", "A", 1))).size)
        assertEquals(2, ArtistRules.shelf(artists, 2).size)
    }

    private fun track(id: String, title: String, artist: String, album: String?, video: String? = null) =
        Song(id = id, title = title, artist = artist, album = album, youtubeId = video)

    @Test
    fun `albums group by folded name and first artist, two songs or more`() {
        val albums = AlbumRules.group(
            listOf(
                track("1", "Zil", "Duman", "Darmaduman"), track("2", "Aman", "Duman feat. Ayşe", "DARMADUMAN", "vid00000001"),
                track("3", "Bal", "Duman, Bora", "Darmaduman"),
                track("4", "Tek", "Duman", "Single"), track("5", "No album", "Duman", null), track("6", "Blank", "Duman", "  "),
                track("7", "A", "Queen", "Jazz"), track("8", "B", "Miles", "Jazz"), track("9", "C", "Queen", "Jazz"),
            ),
        )
        assertEquals(listOf("Darmaduman", "Jazz"), albums.map { it.name })
        assertEquals("the spelling most songs use, songs by title", listOf("2", "3", "1"), albums[0].songs.map { it.id })
        assertEquals("darmaduman|duman", albums[0].key)
        assertEquals("vid00000001", albums[0].coverYoutubeId)
        assertEquals("Queen", albums[1].artist)
        assertEquals(listOf("7", "9"), albums[1].songs.map { it.id })
    }

    @Test
    fun `a song with no album has no key`() = assertNull(AlbumRules.keyOf(track("1", "T", "A", null)))

    @Test
    fun `albums are searched by name and artist`() {
        val list = listOf(Album("a", "Işık", "Duman", null, emptyList()), Album("b", "Jazz", "Queen", null, emptyList()))
        assertEquals(listOf("a"), AlbumRules.sorted(list, "isik", SortBy(SortKey.NAME)).map { it.key })
        assertEquals(listOf("b"), AlbumRules.sorted(list, "queen", SortBy(SortKey.NAME)).map { it.key })
        assertEquals(listOf("b", "a"), AlbumRules.sorted(list, "", SortBy(SortKey.ARTIST, false)).map { it.key })
    }

    @Test
    fun `Home's tiles are pins, then played, then your newest, each once`() {
        val list = listOf(
            Playlist("old", isOwner = true, createdAt = 1), Playlist("new", isOwner = true, createdAt = 9), Playlist("theirs", createdAt = 99),
            Playlist("pin", pinnedByMe = true, pinnedAt = 5, createdAt = 2), Playlist("played", createdAt = 3),
        )
        assertEquals(listOf("pin", "played", "new", "old"), HomeRules.tiles(list, mapOf("played" to 7L, "pin" to 8L, "gone" to 9L)).map { it.id })
        assertEquals(2, HomeRules.tiles(list, emptyMap(), 2).size)
        assertEquals(listOf("new", "old"), HomeRules.yours(list).map { it.id })
        assertEquals("theirs", HomeRules.others(list).first().id)
    }
}
