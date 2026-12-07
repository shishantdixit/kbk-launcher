package com.kbk.launcher.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "2h 05m", "45m", "under 1m". */
fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes <= 0 -> if (ms > 0) "under 1m" else "0m"
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h %02dm".format(Locale.US, minutes % 60)
    }
}

/** Short form for chart labels: "2.1h", "45m". */
fun formatShort(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 60) "${minutes}m" else "%.1fh".format(Locale.US, minutes / 60.0)
}

private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun formatClock(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    clockFormat.format(Instant.ofEpochMilli(epochMs).atZone(zone))

fun formatMinuteOfDay(minute: Int): String =
    clockFormat.format(java.time.LocalTime.of(minute / 60 % 24, minute % 60))

fun formatGoal(minutes: Int): String = formatDuration(minutes * 60_000L)

/** "1 open", "3 opens". */
fun plural(count: Int, one: String, many: String = one + "s"): String = "$count ${if (count == 1) one else many}"
