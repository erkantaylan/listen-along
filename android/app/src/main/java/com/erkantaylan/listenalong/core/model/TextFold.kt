package com.erkantaylan.listenalong.core.model

import java.text.Normalizer

private val DOTS = Regex("[İIı]")
private val MARKS = Regex("\\p{M}+")
private val SPACES = Regex("[\\s\\u00A0]+")

/**
 * The web's `foldText` (frontend/src/features/playlists/playlist-filter.ts):
 * i, ı, I and İ are one letter, accents go (ş = s, ğ = g, ö = o), lower case,
 * single spaces. What every search in a list and every name comparison uses.
 */
fun foldText(text: String?): String =
    Normalizer.normalize(text.orEmpty().replace(DOTS, "i"), Normalizer.Form.NFD)
        .replace(MARKS, "")
        .lowercase(java.util.Locale.ROOT)
        .replace(SPACES, " ")
        .trim()

/** The folded words of a query; none for an empty or blank one. */
fun queryWords(query: String?): List<String> = foldText(query).split(' ').filter { it.isNotEmpty() }

/** [foldText] with everything but letters and digits dropped: how artist names are compared. */
fun nameKey(text: String?): String = foldText(text).filter { it.isLetterOrDigit() }
