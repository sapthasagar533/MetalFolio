package com.sagar.metalfolio.util

/** Coarse "updated X ago" labels for the dashboard price banner. */
object RelativeTime {

    fun agoLabel(nowMillis: Long, thenMillis: Long): String {
        // Future timestamps (clock skew between API and device) read as fresh.
        val minutes = (nowMillis - thenMillis).coerceAtLeast(0) / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 24 * 60 -> "${minutes / 60}h ago"
            else -> "${minutes / (24 * 60)}d ago"
        }
    }
}
