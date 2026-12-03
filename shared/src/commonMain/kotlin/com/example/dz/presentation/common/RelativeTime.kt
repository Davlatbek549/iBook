package com.example.dz.presentation.common

/**
 * How long before [nowMillis] something happened, in the handoff's short form: "5m", "2h", "3d",
 * "3w", "4mo", "2y". Null for anything under a minute, which a screen words as "just now", and for
 * anything in the future — a clock a little ahead of the server's is not news.
 *
 * Epoch millis in and out, like everything in `core/time`; callers holding an `Instant` bridge with
 * `toEpochMilliseconds()`. Months and years are counted in fixed 30- and 365-day steps: at that
 * distance "4mo" is a feel for how long, not a date anyone checks.
 */
fun shortAge(thenMillis: Long, nowMillis: Long): String? {
    val minutes = (nowMillis - thenMillis) / MILLIS_PER_MINUTE
    return when {
        minutes < 1 -> null
        minutes < MINUTES_PER_HOUR -> "${minutes}m"
        minutes < MINUTES_PER_DAY -> "${minutes / MINUTES_PER_HOUR}h"
        minutes < MINUTES_PER_DAY * 7 -> "${minutes / MINUTES_PER_DAY}d"
        minutes < MINUTES_PER_DAY * 30 -> "${minutes / (MINUTES_PER_DAY * 7)}w"
        minutes < MINUTES_PER_DAY * 365 -> "${minutes / (MINUTES_PER_DAY * 30)}mo"
        else -> "${minutes / (MINUTES_PER_DAY * 365)}y"
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 24 * 60L
