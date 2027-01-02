package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.erkantaylan.listenalong.R

/**
 * The palette of DESIGN.md section 2, one to one with the web's theme.css: warm
 * ink surfaces, warm off-white text, apricot for you (selection, playback, the
 * main action) and sky for other people. Dark only: no light scheme, no toggle.
 *
 * Use these names, never literal colours. A new colour goes into DESIGN.md's
 * table with its contrast first.
 */
object Palette {
    // --- Surfaces: page < surface < raised < overlay (each step lighter). ---
    /** `--app-page-bg`: behind everything; the whole page on a phone. */
    val page = Color(0xFF110D0B)
    /** `--app-surface`: the full player. */
    val surface = Color(0xFF1F1917)
    /** `--app-raised`: the mini player, tiles, cards, skeletons. */
    val raised = Color(0xFF2A2220)
    /** `--app-overlay`: menus, bottom sheets, dialogs, snackbars. */
    val overlay = Color(0xFF352B28)
    /** `--app-field-bg`: the well of text fields. */
    val field = Color(0xFF191412)
    /** `--app-hover`: the disabled fill. */
    val hover = Color(0xFF2B2320)
    /** `--app-pressed`: a pressed or dragged row. */
    val pressed = Color(0xFF382E2A)
    /** `--app-overlay-hover`: a pressed row on an overlay. */
    val overlayHover = Color(0xFF43372F)
    /** `--app-btn-tonal` / `-hover`: secondary buttons, idle chips; the seek track. */
    val tonal = Color(0xFF40342F)
    val tonalHover = Color(0xFF4D3F39)
    /** `--bs-bg-3` / `--bs-bg-4`: tonal pressed, ghost pressed on the player. */
    val bg3 = Color(0xFF463933)
    val bg4 = Color(0xFF584942)

    // --- Text ---
    val fg = Color(0xFFF6EDE8)
    /** `--app-text-secondary`: secondary text, icon buttons. */
    val fg2 = Color(0xFFD6C8C0)
    /** `--app-text-muted`: meta lines, hints, times. */
    val fg3 = Color(0xFFB3A39A)
    /** `--app-text-faint`: placeholders, drag handles, disabled. Never text on an overlay, a pressed row or a tint. */
    val fg4 = Color(0xFF9A8A81)

    // --- Borders ---
    val borderSubtle = Color(0xFF342A26)
    val border = Color(0xFF4A3D37)
    /** `--app-border-strong`: inputs, filter chips, overlays (3:1). */
    val borderStrong = Color(0xFF8B7A70)
    val borderHover = Color(0xFFA8968B)

    // --- Accent: you ---
    val accent = Color(0xFFF2A17C)
    val accentHover = Color(0xFFF8B798)
    val accentPressed = Color(0xFFE08B64)
    /** `--app-on-accent`: text and icons on the accent and on the chosen chip. */
    val onAccent = Color(0xFF2A1208)
    /** `--app-accent-text`: links, toggled icons, the current tab. */
    val accentFg = Color(0xFFF7B394)
    /** `--app-accent-text-strong`: the playing title; the chosen chip's fill. */
    val accentFgStrong = Color(0xFFFFD0B8)
    /** `--app-accent-subtle`: selected, current, playing. */
    val accentSubtle = Color(0xFF472B20)
    val accentBorder = Color(0xFFB3714F)
    val focus = Color(0xFFFFE2D3)

    // --- Together: other people (and notices) ---
    val together = Color(0xFF9CBFF5)
    val togetherSolid = Color(0xFF3A68AE)
    val togetherSubtle = Color(0xFF22314A)
    val togetherBorder = Color(0xFF5C80BA)
    val info = together
    val infoSolid = togetherSolid
    val infoSubtle = togetherSubtle
    val infoBorder = togetherBorder

    // --- Status ---
    val danger = Color(0xFFFF9AA2)
    val dangerSolid = Color(0xFFC73B4C)
    val dangerSubtle = Color(0xFF4C2026)
    val dangerBorder = Color(0xFFBD5F69)
    /** `--bs-danger-bg-muted`: a danger button, pressed. */
    val dangerMuted = Color(0xFF632A32)
    val success = Color(0xFF8FD3A0)
    val successSolid = Color(0xFF2A7A45)
    val successSubtle = Color(0xFF1F3A29)
    val successBorder = Color(0xFF559A6A)
    val warning = Color(0xFFEBCB62)
    val warningSolid = Color(0xFFDDB73E)
    val warningSubtle = Color(0xFF40351A)
    val warningBorder = Color(0xFF9C853B)
    /** White text on the solid danger / success fills. */
    val onSolid = Color(0xFFFFFFFF)

    /** `--app-backdrop` behind dialogs and sheets. */
    val backdrop = Color(0x99000000)

    // --- Placeholder covers (`--app-cover-1` ... `-6`), picked by PlaylistCover.index as on the web. ---
    val cover1 = Color(0xFF8F4A30)
    val cover2 = Color(0xFF6D4F94)
    val cover3 = Color(0xFF2C6C6B)
    val cover4 = Color(0xFF7A5B1E)
    val cover5 = Color(0xFF8F4060)
    val cover6 = Color(0xFF4B6936)
    val covers = listOf(cover1, cover2, cover3, cover4, cover5, cover6)

    /** The cover colour for a playlist id (1-based index from [PlaylistCover.index]). */
    fun coverFor(id: String?): Color = covers[PlaylistCover.index(id) - 1]
}

/** DESIGN.md section 4: the space steps, the page inset and the radii. */
object Dimens {
    val space1 = 4.dp
    val space2 = 6.dp
    val space3 = 8.dp
    val space4 = 12.dp
    val space5 = 16.dp
    val space6 = 20.dp
    val space7 = 24.dp
    val space8 = 32.dp

    /** Left and right of page content: text, covers and headings line up on it. */
    val inset = 16.dp
    /** How far a row's fill reaches beyond [inset]. */
    val rowBleed = 8.dp
    /** Between shelves and sections. */
    val section = 28.dp
    /** Around the mini player. */
    val gap = 8.dp

    /** Radius S: song thumbs, badges. */
    val badgeRadius = 6.dp
    /** Radius M: rows, inputs, tiles, menu items. */
    val controlRadius = 8.dp
    /** Radius L: cards, dialogs, menus, the mini player. */
    val panelRadius = 12.dp
    /** Radius XL: the top corners of bottom sheets. */
    val sheetRadius = 20.dp

    /** The smallest touch target anywhere. */
    val touchTarget = 48.dp
    val songThumb = 44.dp
    val rowHeight = 60.dp
}

/** Figtree (SIL OFL, assets/licenses/figtree-OFL.txt): one variable file, one Font per weight used. */
@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: Int) = Font(
    R.font.figtree, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700), figtree(800))

private fun style(size: TextUnit, weight: Int, line: Double, spacing: TextUnit = 0.em, tabular: Boolean = false) = TextStyle(
    fontFamily = Figtree, fontSize = size, fontWeight = FontWeight(weight), lineHeight = line.em, letterSpacing = spacing,
    fontFeatureSettings = if (tabular) "tnum" else null,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** The six text styles of DESIGN.md section 3. Nothing is smaller than [small]. */
object Type {
    /** A page's name. */
    val display = style(28.sp, 800, 1.15, (-0.02).em)
    /** Sections, shelves, the full player's title. */
    val heading = style(20.sp, 700, 1.25, (-0.01).em)
    /** Dialogs, sheets, a collapsed page title. */
    val title = style(16.sp, 600, 1.35)
    /** Row titles, buttons, menu items, inputs. */
    val row = style(15.sp, 500, 1.35)
    val rowStrong = style(15.sp, 600, 1.35)
    /** Second lines and hints. */
    val meta = style(13.sp, 400, 1.4, tabular = true)
    val metaMedium = style(13.sp, 500, 1.4, tabular = true)
    /** Section labels (sentence case, muted). */
    val label = style(13.sp, 600, 1.4, tabular = true)
    /** Badges, tab labels, times. */
    val small = style(12.sp, 500, 1.35, tabular = true)
}

/** The sizes of [Type] alone, for the few places that build a style themselves. */
object TextSizes {
    val display = 28.sp
    val heading = 20.sp
    val title = 16.sp
    val row = 15.sp
    val meta = 13.sp
    val small = 12.sp

    // Until every screen uses [Type].
    val xs = small
    val sm = meta
    val md = title
    val lg = heading
    val xl = display
}

private val colors = darkColorScheme(
    primary = Palette.accent,
    onPrimary = Palette.onAccent,
    primaryContainer = Palette.accentSubtle,
    onPrimaryContainer = Palette.accentFg,
    inversePrimary = Palette.accentFg,
    secondary = Palette.fg2,
    onSecondary = Palette.page,
    secondaryContainer = Palette.tonal,
    onSecondaryContainer = Palette.fg,
    tertiary = Palette.together,
    onTertiary = Palette.page,
    background = Palette.page,
    onBackground = Palette.fg,
    surface = Palette.surface,
    onSurface = Palette.fg,
    surfaceVariant = Palette.raised,
    onSurfaceVariant = Palette.fg3,
    surfaceTint = Palette.surface,
    surfaceBright = Palette.overlay,
    surfaceDim = Palette.page,
    surfaceContainerLowest = Palette.page,
    surfaceContainerLow = Palette.surface,
    surfaceContainer = Palette.surface,
    surfaceContainerHigh = Palette.raised,
    surfaceContainerHighest = Palette.overlay,
    inverseSurface = Palette.fg,
    inverseOnSurface = Palette.page,
    outline = Palette.borderStrong,
    outlineVariant = Palette.borderSubtle,
    error = Palette.danger,
    onError = Palette.onSolid,
    errorContainer = Palette.dangerSubtle,
    onErrorContainer = Palette.danger,
    scrim = Palette.backdrop,
)

private val typography = Typography(
    displayLarge = Type.display, displayMedium = Type.display, displaySmall = Type.display,
    headlineLarge = Type.display, headlineMedium = Type.heading, headlineSmall = Type.heading,
    titleLarge = Type.heading, titleMedium = Type.title, titleSmall = Type.rowStrong,
    bodyLarge = Type.row, bodyMedium = Type.row, bodySmall = Type.meta,
    labelLarge = Type.rowStrong, labelMedium = Type.metaMedium, labelSmall = Type.small,
)

@Composable
fun ListenAlongTheme(content: @Composable () -> Unit) {
    // Light system-bar icons always: the app is dark only.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    MaterialTheme(colorScheme = colors, typography = typography) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(Palette.accent, Palette.accent.copy(alpha = 0.35f)),
            content = content,
        )
    }
}
