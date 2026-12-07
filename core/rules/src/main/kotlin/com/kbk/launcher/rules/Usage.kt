package com.kbk.launcher.rules

/** What happened on the phone, as read from Android's usage events. Times are epoch milliseconds. */
enum class UsageEventType { FOREGROUND, BACKGROUND, SCREEN_OFF, UNLOCK }

data class UsageEvent(val packageName: String?, val type: UsageEventType, val timeMs: Long)

data class AppUsage(val packageName: String, val foregroundMs: Long, val opens: Int)

data class DayUsage(
    val apps: Map<String, AppUsage>,
    val unlocks: Int,
    val firstPickupMs: Long?,
) {
    val totalMs: Long get() = apps.values.sumOf { it.foregroundMs }

    fun usageOf(packages: Collection<String>): Long = packages.sumOf { apps[it]?.foregroundMs ?: 0L }

    /** Apps by time used, most first. */
    fun topApps(): List<AppUsage> = apps.values.filter { it.foregroundMs > 0 }.sortedByDescending { it.foregroundMs }

    companion object {
        val EMPTY = DayUsage(emptyMap(), 0, null)
    }
}

/**
 * Turns a stream of usage events into time per app for one window (normally one day).
 *
 * Events may start before [fromMs] (pass a lookback so an app already open at midnight is counted);
 * time is clipped to [fromMs, untilMs). An app is in front from its FOREGROUND event until it goes to the
 * background, another app comes to the front, or the screen turns off. [ignored] apps (the launcher,
 * this app) end the previous app's session but are never counted themselves.
 */
object UsageCalculator {
    fun compute(
        events: List<UsageEvent>,
        fromMs: Long,
        untilMs: Long,
        ignored: Set<String> = emptySet(),
    ): DayUsage {
        val time = HashMap<String, Long>()
        val opens = HashMap<String, Int>()
        var current: String? = null
        var currentStart = 0L
        var unlocks = 0
        var firstPickup: Long? = null
        var lastClosed: String? = null
        var lastClosedAt = Long.MIN_VALUE

        fun close(at: Long) {
            val pkg = current ?: return
            val start = maxOf(currentStart, fromMs)
            val end = minOf(at, untilMs)
            if (end > start) time[pkg] = (time[pkg] ?: 0L) + (end - start)
            current = null
            lastClosed = pkg
            lastClosedAt = at
        }

        for (e in events.sortedBy { it.timeMs }) {
            if (e.timeMs >= untilMs) break
            when (e.type) {
                UsageEventType.FOREGROUND -> {
                    val pkg = e.packageName ?: continue
                    if (pkg == current) continue
                    close(e.timeMs)
                    if (pkg in ignored) continue
                    // Moving between screens of the same app pauses one activity and resumes the next.
                    val continued = pkg == lastClosed && e.timeMs - lastClosedAt <= CONTINUATION_MS
                    current = pkg
                    currentStart = e.timeMs
                    if (e.timeMs >= fromMs && !continued) opens[pkg] = (opens[pkg] ?: 0) + 1
                }
                UsageEventType.BACKGROUND -> if (e.packageName != null && e.packageName == current) close(e.timeMs)
                UsageEventType.SCREEN_OFF -> close(e.timeMs)
                UsageEventType.UNLOCK -> if (e.timeMs >= fromMs) {
                    unlocks++
                    if (firstPickup == null) firstPickup = e.timeMs
                }
            }
        }
        close(untilMs)

        val packages = time.keys + opens.keys
        val apps = packages.associateWith { AppUsage(it, time[it] ?: 0L, opens[it] ?: 0) }
        return DayUsage(apps, unlocks, firstPickup)
    }

    /** A return to the same app within this gap is the same visit, not a new open. */
    const val CONTINUATION_MS = 2_000L
}
