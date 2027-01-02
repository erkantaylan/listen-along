package com.erkantaylan.listenalong.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.Initials
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PillShape
import com.erkantaylan.listenalong.core.designsystem.PlaylistCover
import com.erkantaylan.listenalong.core.designsystem.coverShape
import com.erkantaylan.listenalong.core.model.CoverArt
import com.erkantaylan.listenalong.core.model.foldText
import java.io.File

/** The covers kept next to downloads (core/storage/CoverStore), for the rows and the player. Provided by the app shell. */
class CoverSource(val saved: Set<String>, val fileFor: (String) -> File)

val LocalCovers = staticCompositionLocalOf { CoverSource(emptySet()) { File("") } }

/** hqdefault.jpg is 4:3 with black bars: enlarged by this, a square crop of it has none. */
const val BARS_ZOOM = 1.34f

/** The colour behind a song with no picture: its artist's, the same everywhere; grey-brown when nobody is named. */
fun placeholderColour(artist: String?): Color {
    val name = foldText(artist?.takeIf { it != "Unknown" })
    return if (name.isEmpty()) Palette.raised else Palette.coverFor(name)
}

/** A music note on the artist's cover colour: a song with no video, and any cover while it loads or when it fails. */
@Composable
fun SongPlaceholder(artist: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(placeholderColour(artist)), contentAlignment = Alignment.Center) {
        Icon(AppIcons.MusicNote, contentDescription = null, tint = Palette.fg.copy(alpha = 0.7f), modifier = Modifier.size(size * 0.45f))
    }
}

/**
 * A song's cover: the saved cover of a downloaded song (works offline), else
 * the public YouTube thumbnail; the placeholder under it while it loads, when
 * it fails, and for songs with no video. Coil decodes it at the size drawn
 * and keeps it in its memory and disk caches.
 */
@Composable
fun SongArt(
    songId: String?, youtubeId: String?, artist: String?, modifier: Modifier = Modifier,
    size: Dp = Dimens.songThumb, shape: Shape = coverShape(size),
) {
    val covers = LocalCovers.current
    val saved = songId != null && songId in covers.saved
    // A large cover takes the larger picture and hides its bars.
    val large = size >= 100.dp
    val model: Any? = when {
        saved -> covers.fileFor(songId!!)
        large -> CoverArt.thumbnailUrl(youtubeId)
        else -> CoverArt.smallUrl(youtubeId)
    }
    Box(modifier.size(size).clip(shape)) {
        SongPlaceholder(artist, size)
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop,
                       modifier = Modifier.size(size).let { if (saved || large) it.scale(BARS_ZOOM) else it })
        }
    }
}

/** An artist: their newest song's picture in a circle, else their initials on their colour. */
@Composable
fun ArtistArt(name: String, coverYoutubeId: String?, modifier: Modifier = Modifier, size: Dp = Dimens.songThumb) {
    Box(modifier.size(size).clip(PillShape)) {
        Initials(PlaylistCover.initials(name), placeholderColour(name), size, PillShape)
        val model = if (size >= 100.dp) CoverArt.thumbnailUrl(coverYoutubeId) else CoverArt.smallUrl(coverYoutubeId)
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop,
                       modifier = Modifier.size(size).let { if (size >= 100.dp) it.scale(BARS_ZOOM) else it })
        }
    }
}

/** Radio, Artists and the like: an icon on a cover colour. */
@Composable
fun IconArt(icon: androidx.compose.ui.graphics.vector.ImageVector, colour: Color, modifier: Modifier = Modifier, size: Dp = Dimens.songThumb, shape: Shape = coverShape(size)) {
    Box(modifier.size(size).clip(shape).background(colour), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Palette.fg, modifier = Modifier.size(size * 0.48f))
    }
}
