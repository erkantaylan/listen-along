package com.erkantaylan.listenalong.core.data

import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.storage.TextStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A playlist, an artist, an album or Radio that was played, and when. */
@Serializable
data class RecentContext(val type: String, val id: String, val name: String = "", val at: Long = 0) {
    val kind: ContextType? get() = ContextType.of(type)
    val key: String get() = "$type:$id"
}

/** Something picked from a search: a song, an artist or a playlist. */
@Serializable
data class RecentItem(val type: String, val id: String, val name: String = "", val sub: String? = null, val cover: String? = null)

/** A search that led somewhere: the words typed, or the result that was used. */
@Serializable
data class RecentSearch(val text: String? = null, val item: RecentItem? = null, val at: Long = 0) {
    val key: String get() = item?.let { "${it.type}:${it.id}" } ?: "text:${text.orEmpty().lowercase()}"
}

/** One versioned object, the same shape as the web's `listen-recents:<users.id>` (DESIGN.md 6.2). Newest first. */
@Serializable
data class Recents(
    val v: Int = 1,
    val contexts: List<RecentContext> = emptyList(),
    val songs: List<String> = emptyList(),
    val searches: List<RecentSearch> = emptyList(),
) {
    /** When each playlist was last played. */
    val playlistsAt: Map<String, Long> get() = contexts.filter { it.kind == ContextType.PLAYLIST }.associate { it.id to it.at }

    fun played(context: PlayContext, at: Long): Recents {
        if (context.type !in KEPT) return this
        val entry = RecentContext(context.type.wire, context.id, context.name, at)
        return copy(contexts = (listOf(entry) + contexts.filter { it.key != entry.key }).take(MAX_CONTEXTS))
    }

    fun heard(songId: String): Recents = copy(songs = (listOf(songId) + songs.filter { it != songId }).take(MAX_SONGS))

    fun searched(search: RecentSearch): Recents =
        copy(searches = (listOf(search) + searches.filter { it.key != search.key }).take(MAX_SEARCHES))

    fun withoutSearch(key: String): Recents = copy(searches = searches.filter { it.key != key })

    companion object {
        const val MAX_CONTEXTS = 30
        const val MAX_SONGS = 50
        const val MAX_SEARCHES = 10
        private val KEPT = setOf(ContextType.PLAYLIST, ContextType.ARTIST, ContextType.ALBUM, ContextType.RADIO)
    }
}

/**
 * What was played and searched lately, on this phone only: never sent
 * anywhere. One file per server and account ([store] of [key]), forgotten on
 * sign-out. Names are only for what can no longer be looked up by id:
 * playlists are always drawn from the live list, so one that is gone or went
 * private never shows its old name.
 */
class RecentsStore(
    private val key: () -> String,
    private val store: (key: String) -> TextStore,
    private val now: () -> Long = System::currentTimeMillis,
    /** Nothing is kept while nobody is signed in: it would be handed to whoever signs in next. */
    private val signedIn: () -> Boolean = { true },
) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private var owner = key()

    private val _recents = MutableStateFlow(read(owner))
    val recents: StateFlow<Recents> = _recents.asStateFlow()

    private fun read(key: String): Recents =
        store(key).read()?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<Recents>(it) }.getOrNull() } ?: Recents()

    /** Another server or account: theirs. */
    @Synchronized
    fun reload() {
        val next = key()
        if (next == owner) return
        // The same sign-in, whose account was only just learnt (a session from an older version): what was kept so far is theirs.
        val carried = _recents.value.takeIf { owner.endsWith("|") && next.startsWith(owner) }
        owner = next
        val saved = read(next)
        if (carried == null) {
            _recents.value = saved
            return
        }
        _recents.value = if (saved == Recents()) carried else saved
        // Theirs from now on: left where it was, the next account to sign in would be given it too.
        runCatching {
            if (carried != Recents()) store(next).write(json.encodeToString(Recents.serializer(), _recents.value))
            store(next.substringBeforeLast('|') + "|").write("")
        }
    }

    @Synchronized
    private fun change(block: (Recents) -> Recents) {
        reload()
        if (!signedIn()) return
        val next = block(_recents.value)
        if (next == _recents.value) return
        _recents.value = next
        runCatching { store(owner).write(json.encodeToString(Recents.serializer(), next)) }
    }

    fun played(context: PlayContext?, songId: String) = change { r ->
        r.heard(songId).let { if (context != null) it.played(context, now()) else it }
    }

    fun searchedText(text: String) = text.trim().takeIf { it.isNotEmpty() }?.let { t -> change { it.searched(RecentSearch(text = t, at = now())) } } ?: Unit

    fun searchedItem(item: RecentItem) = change { it.searched(RecentSearch(item = item, at = now())) }

    fun removeSearch(key: String) = change { it.withoutSearch(key) }

    fun clearSearches() = change { it.copy(searches = emptyList()) }

    /** Signing out forgets everything. */
    fun clear() = change { Recents() }
}
