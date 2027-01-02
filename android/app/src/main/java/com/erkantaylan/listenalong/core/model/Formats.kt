package com.erkantaylan.listenalong.core.model

/** "512 KB", "3.4 MB", "1.20 GB". */
fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format(java.util.Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
}

/** How long a list is: "48 min", "1 h 12 min", "35 sec". */
fun formatLength(seconds: Double): String {
    val s = seconds.toLong()
    val minutes = Math.round(seconds / 60.0)
    return when {
        s < 60 -> "$s sec"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

/** The length of a list of songs, "about ..." when some do not say theirs; null when none does. */
fun lengthOf(durations: List<Double?>): String? {
    val known = durations.filterNotNull().filter { it > 0 }
    if (known.isEmpty()) return null
    return formatLength(known.sum()).let { if (known.size < durations.size) "about $it" else it }
}
