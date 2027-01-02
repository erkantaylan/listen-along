package com.erkantaylan.listenalong.core.data

import com.erkantaylan.listenalong.core.domain.SortBy
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.storage.TextStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * How lists were left: each playlist's sort (the last 50 set), the other
 * lists' sorts and the Library's kind chip. Small, on this phone only.
 */
class ListPrefs(private val store: TextStore) {
    @Serializable
    private data class Saved(val playlistSorts: List<List<String>> = emptyList(), val sorts: Map<String, String> = emptyMap(), val kind: String? = null)

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private var saved: Saved = store.read()?.let { runCatching { json.decodeFromString<Saved>(it) }.getOrNull() } ?: Saved()

    private fun write(next: Saved) {
        saved = next
        runCatching { store.write(json.encodeToString(Saved.serializer(), next)) }
    }

    private fun direction(by: SortBy) = if (by.ascending) "asc" else "desc"

    private fun parse(key: String?, dir: String?): SortBy? = SortKey.of(key)?.let { SortBy(it, dir != "desc") }

    fun playlistSort(playlistId: String): SortBy =
        saved.playlistSorts.firstOrNull { it.getOrNull(0) == playlistId }?.let { parse(it.getOrNull(1), it.getOrNull(2)) } ?: SortBy.Custom

    fun setPlaylistSort(playlistId: String, by: SortBy) = write(
        saved.copy(playlistSorts = (listOf(listOf(playlistId, by.key.wire, direction(by))) + saved.playlistSorts.filter { it.getOrNull(0) != playlistId }).take(MAX_PLAYLISTS)),
    )

    /** The sort of a list by name ("playlists", "artists", ...), when it is one of [allowed]. */
    fun sort(list: String, allowed: List<SortKey>, default: SortBy = SortBy(allowed.first())): SortBy =
        saved.sorts[list]?.split(':')?.let { parse(it.getOrNull(0), it.getOrNull(1)) }?.takeIf { it.key in allowed } ?: default

    fun setSort(list: String, by: SortBy) = write(saved.copy(sorts = saved.sorts + (list to "${by.key.wire}:${direction(by)}")))

    /** The Library tab's last chosen kind. */
    var libraryKind: String?
        get() = saved.kind
        set(value) = write(saved.copy(kind = value))

    companion object {
        const val MAX_PLAYLISTS = 50
    }
}
