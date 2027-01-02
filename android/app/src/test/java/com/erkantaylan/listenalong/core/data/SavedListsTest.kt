package com.erkantaylan.listenalong.core.data

import com.erkantaylan.listenalong.core.domain.SortBy
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.network.ApiException
import com.erkantaylan.listenalong.core.storage.MemoryTextStore
import com.erkantaylan.listenalong.testing.FakeApi
import com.erkantaylan.listenalong.testing.song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** What is saved per server and account: artists, stations, recents; and the lists' sorts. */
class SavedListsTest {
    private val api = FakeApi()
    private var account = "s|u1"
    private var clock = 1_000_000_000L
    private val stores = mutableMapOf<String, MemoryTextStore>()
    private fun store(name: String) = stores.getOrPut(name) { MemoryTextStore() }

    private fun artists() = ArtistRepository({ api }, { account }, store("artists"), { store("artist-$it") }, { clock })

    @Test
    fun `artists are saved, and shown again with no connection`() = runTest {
        api.artistList = listOf(Artist("duman", "Duman", 3))
        api.artistSongs["duman"] = listOf(song("1", "Ağlama", "Duman"))
        val repo = artists()
        assertNull(repo.artists.value.value)
        repo.refresh()
        assertEquals("duman", repo.byName["duman"]?.key)
        assertFalse(repo.songs("duman").fromCache)

        api.fail = IOException("no route")
        val later = artists()
        assertEquals(listOf("Duman"), later.artists.value.value?.map { it.name })
        later.refresh()
        assertTrue(later.artists.value.stale)
        assertEquals("the saved list stays", 1, later.artists.value.value?.size)
        val songs = later.songs("duman")
        assertTrue(songs.fromCache)
        assertEquals("1", songs.value.songs.single().id)
    }

    @Test
    fun `another account never sees the saved copy`() = runTest {
        api.artistList = listOf(Artist("duman", "Duman", 3))
        artists().refresh()
        account = "s|u2"
        assertNull(artists().artists.value.value)
    }

    @Test
    fun `a server without artists hides them, it is not an error`() = runTest {
        api.artistList = null
        val repo = artists()
        repo.refresh()
        assertFalse(repo.artists.value.supported)
        assertNull(repo.artists.value.error)
    }

    @Test
    fun `an unforced refresh asks at most every ten minutes`() = runTest {
        val repo = artists()
        repo.refresh(force = false)
        repo.refresh(force = false)
        assertEquals(1, api.calls.count { it == "artists" })
        clock += ArtistRepository.FRESH_MS + 1
        repo.refresh(force = false)
        assertEquals(2, api.calls.count { it == "artists" })
    }

    @Test
    fun `stations give Radio its songs and the albums, from three albums on`() = runTest {
        val repo = StationRepository({ api }, { account }, store("station"), { clock }, Dispatchers.Unconfined)
        fun album(n: Int) = (1..2).map { song("$n-$it", artist = "Duman").copy(album = "Album $n") }
        api.station = album(1) + album(2)
        repo.refresh()
        assertTrue("two are not worth a place", repo.albums.value.isEmpty())
        assertNull(repo.albumFor("1-1"))
        api.station = album(1) + album(2) + album(3)
        repo.refresh()
        assertEquals(3, repo.albums.value.size)
        assertEquals("Album 2", repo.albumFor("2-1")?.name)
        api.station = null
        repo.refresh()
        assertFalse(repo.songs.value.supported)
    }

    private fun recents() = RecentsStore({ account }, { store("recents-$it") }, { clock++ })

    @Test
    fun `recents keep the newest first, each context once`() {
        val r = recents()
        r.played(PlayContext.playlist("p1", "Road"), "s1")
        r.played(PlayContext.Radio, "s2")
        r.played(PlayContext.playlist("p1", "Road trip"), "s1")
        r.played(PlayContext.Library, "s3")
        r.played(null, "s4")
        val now = r.recents.value
        assertEquals(listOf("playlist:p1", "radio:all"), now.contexts.map { it.key })
        assertEquals("Road trip", now.contexts[0].name)
        assertEquals(listOf("s4", "s3", "s1", "s2"), now.songs)
        assertEquals(setOf("p1"), now.playlistsAt.keys)
        assertEquals("they are read back", now, recents().recents.value)
    }

    @Test
    fun `recents are bounded`() {
        val r = recents()
        repeat(60) {
            r.played(PlayContext.playlist("p$it", "P"), "s$it")
            r.searchedText("q$it")
        }
        assertEquals(Recents.MAX_CONTEXTS, r.recents.value.contexts.size)
        assertEquals(Recents.MAX_SONGS, r.recents.value.songs.size)
        assertEquals(Recents.MAX_SEARCHES, r.recents.value.searches.size)
        assertEquals("q59", r.recents.value.searches[0].text)
    }

    @Test
    fun `searches are removable, and signing out forgets everything`() {
        val r = recents()
        r.searchedText("  duman ")
        r.searchedItem(RecentItem("artist", "duman", "Duman"))
        r.searchedItem(RecentItem("artist", "duman", "Duman"))
        r.searchedText("   ")
        assertEquals(listOf("artist:duman", "text:duman"), r.recents.value.searches.map { it.key })
        r.removeSearch("text:duman")
        assertEquals(1, r.recents.value.searches.size)
        r.clear()
        assertEquals(Recents(), recents().recents.value)
    }

    @Test
    fun `recents belong to one account`() {
        val r = recents()
        r.played(PlayContext.Radio, "s1")
        account = "s|u2"
        r.reload()
        assertTrue(r.recents.value.contexts.isEmpty())
        account = "s|u1"
        r.reload()
        assertEquals(1, r.recents.value.contexts.size)
    }

    @Test
    fun `recents kept before the account was known go to it, and to nobody after it`() {
        account = "s|"
        val r = recents()
        r.played(PlayContext.playlist("mine", "Private"), "s1")
        account = "s|u1"
        r.reload()
        assertEquals("mine", r.recents.value.contexts.single().id)
        assertEquals("saved under the account at once", 1, recents().recents.value.contexts.size)
        r.clear()
        account = "s|"
        r.reload()
        account = "s|u2"
        r.reload()
        assertEquals(Recents(), r.recents.value)
    }

    @Test
    fun `junk in a store reads as nothing`() {
        store("recents-$account").write("{nope")
        store("prefs").write("[]")
        assertEquals(Recents(), recents().recents.value)
        assertEquals(SortBy.Custom, ListPrefs(store("prefs")).playlistSort("p"))
    }

    @Test
    fun `a playlist's sort is kept, the last fifty`() {
        val prefs = ListPrefs(store("prefs"))
        repeat(60) { prefs.setPlaylistSort("p$it", SortBy(SortKey.TITLE)) }
        prefs.setPlaylistSort("p20", SortBy(SortKey.ARTIST, false))
        prefs.setSort("artists", SortBy(SortKey.MOST_SONGS))
        prefs.libraryKind = "songs"
        val again = ListPrefs(store("prefs"))
        assertEquals(SortBy.Custom, again.playlistSort("p0"))
        assertEquals(SortBy(SortKey.ARTIST, false), again.playlistSort("p20"))
        assertEquals(SortBy(SortKey.MOST_SONGS, false), again.sort("artists", listOf(SortKey.NAME, SortKey.MOST_SONGS)))
        assertEquals("a sort this list does not have", SortBy(SortKey.NAME), again.sort("artists", listOf(SortKey.NAME)))
        assertEquals("songs", again.libraryKind)
    }

    @Test
    fun `a pin shows at once and is put back when the server refuses`() = runTest {
        api.addPlaylist("p1", "Road", listOf("s1"))
        val repo = PlaylistRepository({ api }, PlaylistCache(MemoryTextStore(), { MemoryTextStore() }))
        repo.playlists()
        repo.setPinned("p1", true)
        assertTrue(repo.cachedPlaylists()!!.single().pinnedByMe)
        api.fail = ApiException(403, "no")
        runCatching { repo.setPinned("p1", false) }
        assertTrue(repo.cachedPlaylists()!!.single().pinnedByMe)
    }
}
