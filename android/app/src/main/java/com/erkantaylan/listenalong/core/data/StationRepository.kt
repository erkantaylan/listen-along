package com.erkantaylan.listenalong.core.data

import com.erkantaylan.listenalong.core.domain.Album
import com.erkantaylan.listenalong.core.domain.AlbumRules
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.network.ApiException
import com.erkantaylan.listenalong.core.network.ApiProvider
import com.erkantaylan.listenalong.core.storage.SavedCopy
import com.erkantaylan.listenalong.core.storage.TextStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.IOException

/**
 * Every listenable song of the library in one answer
 * (`GET /api/stations/all/songs`): what Radio plays, and, since each song
 * carries its album, what the albums are made of ([AlbumRules]). Saved per
 * server and account, so both are there at once and offline.
 */
class StationRepository(
    private val api: ApiProvider,
    private val key: () -> String,
    store: TextStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.Default,
) {
    private val saved = SavedCopy(store, ListSerializer(Song.serializer()))

    private val _songs = MutableStateFlow(Shared<Song>())
    val songs: StateFlow<Shared<Song>> = _songs.asStateFlow()

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    /** Albums of two songs or more, by name; empty while there are too few to be worth a place. */
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    /** Song id to album key, for the song menu's "Go to album" (a playlist's song does not say its album). */
    @Volatile private var albumOf: Map<String, String> = emptyMap()

    @Volatile private var fetchedAt = 0L

    /** The saved copy of the server and account in force (at start, and when they change). Reads a file: off the main thread. */
    suspend fun loadSaved() {
        fetchedAt = 0
        withContext(io) {
            val copy = saved.read(key())?.value
            // The server's answer can be here before a large file is read: it is the newer one.
            if (fetchedAt == 0L) show(Shared(copy))
        }
    }

    private fun show(next: Shared<Song>) {
        val albums = AlbumRules.group(next.value.orEmpty()).takeIf { it.size >= AlbumRules.MIN_ALBUMS }.orEmpty()
        albumOf = buildMap { albums.forEach { a -> a.songs.forEach { put(it.id, a.key) } } }
        _songs.value = next
        _albums.value = albums
    }

    fun albumFor(songId: String?): Album? = songId?.let { albumOf[it] }?.let(::album)

    fun album(albumKey: String): Album? = _albums.value.firstOrNull { it.key == albumKey }

    /** Fetches the songs; keeps the old ones when that fails. [force] false: only when they are older than ten minutes. */
    suspend fun refresh(force: Boolean = true) {
        if (!force && now() - fetchedAt < ArtistRepository.FRESH_MS) return
        val client = api() ?: return
        val owner = key()
        try {
            val list = client.stationSongs()
            if (owner != key()) return
            withContext(io) {
                fetchedAt = now()
                saved.write(owner, list, now())
                show(Shared(list))
            }
        } catch (e: IOException) {
            if (owner != key()) return
            if (e is ApiException && e.code == 404) show(Shared(emptyList(), supported = false))
            else _songs.value = _songs.value.copy(stale = true, error = PlaylistRepository.describe(e))
        }
    }
}
