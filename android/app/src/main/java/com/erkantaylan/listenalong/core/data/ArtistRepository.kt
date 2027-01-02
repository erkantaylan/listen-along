package com.erkantaylan.listenalong.core.data

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import com.erkantaylan.listenalong.core.domain.ArtistRules
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.ArtistSongs
import com.erkantaylan.listenalong.core.network.ApiException
import com.erkantaylan.listenalong.core.network.ApiProvider
import com.erkantaylan.listenalong.core.storage.SavedCopy
import com.erkantaylan.listenalong.core.storage.TextStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import java.io.IOException

/** A list that is fetched whole, kept in memory and saved for the next start. */
data class Shared<T>(
    /** Null: not known yet (nothing saved, nothing fetched). */
    val value: List<T>? = null,
    /** False: this server has no such endpoint (404); its sections are hidden. */
    val supported: Boolean = true,
    /** The last fetch failed: [value] is the saved copy. */
    val stale: Boolean = false,
    val error: String? = null,
)

/**
 * The library's artists and their songs (`GET /api/artists`). The list is
 * shared by Home's shelf, Library ▸ Artists, Search and the song menu's "Go to
 * artist"; it and every artist page opened are saved per server and account
 * ([key]), so they show at once and offline.
 */
class ArtistRepository(
    private val api: ApiProvider,
    private val key: () -> String,
    listStore: TextStore,
    private val songsStore: (artistKey: String) -> TextStore,
    private val now: () -> Long = System::currentTimeMillis,
    /** Where the copies are written: the list is long enough to be felt on the main thread. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val saved = SavedCopy(listStore, ListSerializer(Artist.serializer()))

    private val _artists = MutableStateFlow(Shared<Artist>())
    val artists: StateFlow<Shared<Artist>> = _artists.asStateFlow()

    /** Folded name to artist, for [ArtistRules.named]. Rebuilt with the list. */
    @Volatile var byName: Map<String, Artist> = emptyMap()
        private set

    private var fetchedAt = 0L

    init {
        loadSaved()
    }

    /** The saved copy of the server and account in force (at start, and when they change). */
    fun loadSaved() {
        fetchedAt = 0
        show(Shared(saved.read(key())?.value))
    }

    private fun show(next: Shared<Artist>) {
        byName = ArtistRules.index(next.value.orEmpty())
        _artists.value = next
    }

    /** Fetches the list; quietly keeps the old one when that fails. [force] false: only when it is older than ten minutes. */
    suspend fun refresh(force: Boolean = true) {
        if (!force && now() - fetchedAt < FRESH_MS) return
        val client = api() ?: return
        val owner = key()
        try {
            val list = client.artists()
            if (owner != key()) return
            fetchedAt = now()
            show(Shared(list))
            withContext(io) { saved.write(owner, list, now()) }
        } catch (e: IOException) {
            if (owner != key()) return
            val gone = e is ApiException && e.code == 404
            _artists.value = if (gone) Shared(emptyList(), supported = false)
                             else _artists.value.copy(stale = true, error = PlaylistRepository.describe(e))
        }
    }

    fun cachedSongs(artistKey: String): ArtistSongs? = copy(artistKey).read(key())?.value

    /** An artist's songs: the server's, or the saved copy when it cannot be reached. A 4xx is thrown. */
    suspend fun songs(artistKey: String): Loaded<ArtistSongs> {
        val client = api() ?: throw IOException("No server set — see Settings")
        val owner = key()
        return try {
            Loaded(client.artistSongs(artistKey).also { withContext(io) { copy(artistKey).write(owner, it, now()) } })
        } catch (e: IOException) {
            if (!PlaylistRepository.canFallBack(e)) throw e
            val record = copy(artistKey).read(owner) ?: throw e
            Loaded(record.value, fromCache = true, savedAt = record.savedAt, error = PlaylistRepository.describe(e))
        }
    }

    private fun copy(artistKey: String) = SavedCopy(songsStore(PlaylistCache.safeId(artistKey)), ArtistSongs.serializer())

    companion object {
        const val FRESH_MS = 10 * 60_000L
    }
}
