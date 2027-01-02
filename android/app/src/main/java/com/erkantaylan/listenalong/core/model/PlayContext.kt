package com.erkantaylan.listenalong.core.model

/** What a queue was started from. [wire] is what is saved (recents) and carried by the player's items. */
enum class ContextType(val wire: String) {
    PLAYLIST("playlist"), ARTIST("artist"), ALBUM("album"), RADIO("radio"),
    LIBRARY("library"), DOWNLOADS("downloads"), SEARCH("search"), RECENT("recent");

    companion object {
        fun of(wire: String?): ContextType? = entries.firstOrNull { it.wire == wire }
    }
}

/** The list a song is played from: "Playing from [name]", and where tapping that leads. */
data class PlayContext(val type: ContextType, val id: String, val name: String) {
    /** The same list, whatever it is called now. */
    val key: String get() = "${type.wire}:$id"

    companion object {
        fun playlist(id: String, name: String) = PlayContext(ContextType.PLAYLIST, id, name)
        fun artist(key: String, name: String) = PlayContext(ContextType.ARTIST, key, name)
        fun album(key: String, name: String) = PlayContext(ContextType.ALBUM, key, name)
        val Radio = PlayContext(ContextType.RADIO, "all", "Radio")
        val Library = PlayContext(ContextType.LIBRARY, "", "Library")
        val Downloads = PlayContext(ContextType.DOWNLOADS, "", "Downloads")
        val Search = PlayContext(ContextType.SEARCH, "", "Search")
        val RecentlyAdded = PlayContext(ContextType.RECENT, "", "Recently added")
    }
}
