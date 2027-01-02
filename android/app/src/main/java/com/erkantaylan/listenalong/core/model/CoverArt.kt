package com.erkantaylan.listenalong.core.model

/**
 * A song's cover: the public YouTube thumbnail the web shows too
 * (`https://i.ytimg.com/vi/<youtube_id>/hqdefault.jpg`). Public on purpose:
 * it is fetched by a client that never carries the session (core/network
 * ImageHttp), and the server's authenticated `/api/covers` is not used.
 */
object CoverArt {
    const val DEFAULT_BASE = "https://i.ytimg.com/vi/"

    /** Debug builds may point this at the stub (`--es thumbs …`), so the dev loop never asks YouTube. */
    @Volatile
    var base: String = DEFAULT_BASE

    /** YouTube ids are 11 characters of [A-Za-z0-9_-]; anything else is not put into a URL. */
    private val ID = Regex("^[A-Za-z0-9_-]{6,32}$")

    /** The 16:9 picture with no black bars (320x180), for rows, tiles and anything up to 100dp. */
    fun smallUrl(youtubeId: String?): String? =
        youtubeId?.trim()?.takeIf { ID.matches(it) }?.let { "$base$it/mqdefault.jpg" }

    /** The largest picture, which not every video has (a 404 then): over [thumbnailUrl] in the full player. */
    fun largeUrl(youtubeId: String?): String? =
        youtubeId?.trim()?.takeIf { ID.matches(it) }?.let { "$base$it/maxresdefault.jpg" }

    /** 480x360 with black bars burnt in above and below a 16:9 picture: drawn 1.34 times larger, the bars fall outside. */
    fun thumbnailUrl(youtubeId: String?): String? =
        youtubeId?.trim()?.takeIf { ID.matches(it) }?.let { "$base$it/hqdefault.jpg" }
}
