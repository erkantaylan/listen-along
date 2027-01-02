package com.erkantaylan.listenalong.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One song in the server's music library, as `GET /api/library` returns it.
 *
 * Everything except the id is optional on purpose: legacy songs migrated from
 * the old cache can lack an artist, an album or a duration, and the app must
 * still list and download them.
 */
@Serializable
data class Song(
    val id: String,
    @SerialName("youtube_id") val youtubeId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    /** The server sends a number; it can be fractional for some uploads. */
    @SerialName("duration_sec") val durationRaw: Double? = null,
    @SerialName("uploaded_by") val uploadedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    /** Open "needs replacement" reports (oldest first); the server sends them with every song. */
    val reports: List<SongReport> = emptyList(),
    @SerialName("report_count") val reportCount: Int = reports.size,
) {
    val durationSec: Int? get() = durationRaw?.roundToInt()
}

/**
 * One open "Mark as broken — needs replacement" report on a song
 * (backend/src/songReports.js `toView`). [mine] is true for the token
 * owner's own report, the only one they can edit or withdraw. No user ids
 * of other people are ever sent, only the reporter's display name.
 */
@Serializable
data class SongReport(
    val id: String,
    val reason: String? = null,
    @SerialName("reported_by") val reportedBy: String = "someone",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val mine: Boolean = false,
)

/** `POST /api/library/:id/report` → `{ report, song }` (the song with every open report). */
@Serializable
data class ReportResult(val report: SongReport, val song: Song? = null)

@Serializable
data class LibraryPage(
    val songs: List<Song> = emptyList(),
    val total: Int = songs.size,
)

/** `GET /api/me` with the app's session: who is signed in (backend/src/mobileAuth.js). */
@Serializable
data class Me(val name: String = "", val user: MeUser? = null)

@Serializable
data class MeUser(val id: String, val name: String? = null, val status: String? = null)

enum class Visibility(val param: String) {
    PUBLIC("public"),
    PRIVATE("private");

    companion object {
        fun of(value: String?): Visibility = if (value == "private") PRIVATE else PUBLIC
    }
}

/**
 * A playlist as `GET /api/playlists` describes it. [isOwner] and [canManage]
 * come from the server, which is the only judge of who may do what: the app
 * just hides buttons the server would refuse anyway, and shows its error when
 * it refuses something.
 */
@Serializable
data class Playlist(
    val id: String,
    val name: String? = null,
    val visibility: String = "public",
    val ownerId: String? = null,
    val ownerName: String? = null,
    val isOwner: Boolean = false,
    /** Owner-only actions: rename, visibility and delete. */
    val canManage: Boolean = false,
    /**
     * May change the song list (add, remove, reorder): public → anyone signed
     * in, private → the owner. Older servers do not send it; see [editable].
     */
    val canEdit: Boolean? = null,
    val pinned: Boolean = false,
    /** Your own pin (`PUT|DELETE /api/playlists/:id/pin`), and when. */
    val pinnedByMe: Boolean = false,
    val pinnedAt: Long? = null,
    val userCount: Int = 0,
    val songCount: Int = 0,
    val createdAt: Long? = null,
) {
    val isPrivate: Boolean get() = Visibility.of(visibility) == Visibility.PRIVATE
    /** The server's `canEdit`, else its rule: a public playlist is anyone's, a private one its owner's. */
    val editable: Boolean get() = canEdit ?: (!isPrivate || isOwner)
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "Untitled playlist"

    /** The web's muted line: "by you", "by Ayşe", or "shared" for an ownerless legacy playlist. */
    val ownerLine: String
        get() = when {
            isOwner -> "by you"
            ownerId == null -> "shared"
            !ownerName.isNullOrBlank() -> "by $ownerName"
            else -> "by someone else"
        }
}

@Serializable
data class PlaylistList(val playlists: List<Playlist> = emptyList())

/**
 * One entry of a playlist (`GET /api/playlists/:id/songs`). The entry id is
 * the handle for removing and moving it; [libraryId] is the library song
 * behind it, null when the entry is something the library does not have
 * (an old YouTube-only queue entry), which can be neither played nor
 * downloaded from here.
 */
@Serializable
data class PlaylistEntry(
    val position: Int = 0,
    @SerialName("entry_id") val entryId: String,
    @SerialName("library_id") val libraryId: String? = null,
    @SerialName("youtube_id") val youtubeId: String? = null,
    /** The queue's title: "Title - Artist" when the song has an artist. */
    val title: String = "",
    val artist: String? = null,
    @SerialName("duration_sec") val durationRaw: Double? = null,
    val url: String? = null,
    val thumbnail: String? = null,
    @SerialName("added_by") val addedBy: String? = null,
    /** Milliseconds; null for entries from before the server kept it. */
    @SerialName("added_at") val addedAt: Long? = null,
) {
    val playable: Boolean get() = !libraryId.isNullOrBlank()

    /** The title without the " - Artist" the server appends to queue entries. */
    val cleanTitle: String
        get() {
            val a = artist?.trim().orEmpty()
            val t = title.trim()
            return if (a.isNotEmpty() && t.endsWith(" - $a") && t.length > a.length + 3) t.dropLast(a.length + 3) else t
        }

    /** The library song behind this entry, for playing and downloading. Null when there is none. */
    fun toSong(): Song? = libraryId?.takeIf { it.isNotBlank() }?.let {
        Song(
            id = it,
            youtubeId = youtubeId,
            title = cleanTitle,
            artist = artist?.takeIf { a -> a != "Unknown" }.orEmpty(),
            durationRaw = durationRaw,
        )
    }
}

/**
 * A playlist's songs. [songs] is required: an answer without it is not an
 * empty playlist but an unreadable answer (kept from the cache, never a
 * reason for playlist sync to remove anything).
 */
@Serializable
data class PlaylistSongs(
    val playlist: Playlist? = null,
    val songs: List<PlaylistEntry>,
)

@Serializable
data class AddSongsSummary(
    val total: Int = 0,
    val added: Int = 0,
    @SerialName("already_in_playlist") val alreadyInPlaylist: Int = 0,
    @SerialName("not_in_library") val notInLibrary: Int = 0,
    val invalid: Int = 0,
)

/** What became of one song: `added` (with its new entry's id), `already_in_playlist`, `not_in_library`, `invalid`. */
@Serializable
data class AddSongResult(val status: String = "", @SerialName("entry_id") val entryId: String? = null)

@Serializable
data class AddSongsResult(
    val summary: AddSongsSummary = AddSongsSummary(),
    /** One per song asked for, in order: the entry ids are what Undo removes. */
    val results: List<AddSongResult> = emptyList(),
    @SerialName("song_count") val songCount: Int = 0,
)

/** The `sort` values the server understands. */
enum class SortOrder(val param: String, val label: String) {
    RECENT("recent", "Recent"),
    TITLE("title", "Title"),
    ARTIST("artist", "Artist"),
    /** The Search tab: the server ranks, and folds Turkish letters (the plain sorts do not). Not in a sort menu. */
    RELEVANCE("relevance", "Best match"),
}

/** An artist of the library (`GET /api/artists`): everyone a song's credit names. */
@Serializable
data class Artist(
    val key: String,
    val name: String = "",
    val count: Int = 0,
    @SerialName("duration_sec") val durationSec: Double = 0.0,
    @SerialName("cover_youtube_id") val coverYoutubeId: String? = null,
)

@Serializable
data class ArtistList(val artists: List<Artist>)

/** `GET /api/artists/:key/songs`: the artist and their songs, by title. */
@Serializable
data class ArtistSongs(
    val key: String,
    val name: String = "",
    @SerialName("cover_youtube_id") val coverYoutubeId: String? = null,
    val songs: List<Song>,
) {
    val artist: Artist get() = Artist(key, name, songs.size, songs.sumOf { it.durationRaw ?: 0.0 }, coverYoutubeId)
}

/** `GET /api/stations/all/songs`: every song that is not broken, each with its album. */
@Serializable
data class StationSongs(val songs: List<Song>)

/** "3:07", or "1:02:45" past the hour. Blank when unknown. */
fun formatDuration(seconds: Int?): String {
    if (seconds == null || seconds < 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/**
 * `GET /api/app/latest` (backend/src/features/app-release): the newest Android
 * release on GitHub, as the web's /app page offers it. Always 200; when GitHub
 * cannot be reached [available] is false with [reason] `unavailable`.
 */
@Serializable
data class AppLatest(
    val available: Boolean = false,
    val reason: String? = null,
    val version: String? = null,
    val tag: String? = null,
    val releaseUrl: String? = null,
    val apk: AppApk? = null,
    val releasesUrl: String? = null,
)

@Serializable
data class AppApk(val name: String = "", val url: String = "", val size: Long? = null)
