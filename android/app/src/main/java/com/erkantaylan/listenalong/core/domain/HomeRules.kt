package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Playlist

/** What Home shows of the playlists (DESIGN.md 6.1). Pure. */
object HomeRules {
    /** Six on a phone, Radio included, which is always the last. */
    const val TILES = 6
    const val CARDS = 20

    /** The playlists of the top grid: pinned first, then the most recently played, then your newest. */
    fun tiles(playlists: List<Playlist>, playedAt: Map<String, Long>, limit: Int = TILES - 1): List<Playlist> {
        val pinned = playlists.filter { it.pinnedByMe }.sortedByDescending { it.pinnedAt ?: 0 }
        val played = playlists.filter { it.id in playedAt }.sortedByDescending { playedAt[it.id] }
        val mine = playlists.filter { it.isOwner }.sortedByDescending { it.createdAt ?: 0 }
        return (pinned + played + mine).distinctBy { it.id }.take(limit)
    }

    private fun newest(list: List<Playlist>) = list.sortedByDescending { it.createdAt ?: 0 }.take(CARDS)

    fun yours(playlists: List<Playlist>): List<Playlist> = newest(playlists.filter { it.isOwner })

    fun others(playlists: List<Playlist>): List<Playlist> = newest(playlists.filter { !it.isOwner })
}
