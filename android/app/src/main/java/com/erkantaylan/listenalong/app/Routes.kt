package com.erkantaylan.listenalong.app

import kotlinx.serialization.Serializable

/*
 * Type-safe navigation routes (Navigation Compose). Each destination gets its
 * own ViewModel, scoped to its back stack entry; arguments travel in the
 * route (a playlist's id), never in a shared object.
 *
 * Each of the three tabs has a NavHost and a back stack of its own: its root,
 * and over it any of the pages below. A playlist opened from Home stays in
 * Home. The full player and its queue are overlays above all of them, not
 * destinations: the mini player and the notification open them over whatever
 * is on screen.
 */

@Serializable
data object HomeRoute

@Serializable
data object SearchRoute

/** Library: one page whose kind chips choose the list (Playlists, Songs, Artists, Albums, Downloads). */
@Serializable
data object LibraryRoute

@Serializable
data class PlaylistRoute(val id: String)

/** Adding songs to a playlist from inside it. */
@Serializable
data class AddSongsRoute(val id: String)

@Serializable
data class ArtistRoute(val key: String)

@Serializable
data class AlbumRoute(val key: String)

@Serializable
data object RadioRoute

@Serializable
data object SettingsRoute
