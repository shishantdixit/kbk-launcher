package com.kbk.launcher.rules

/**
 * The KBK Detox challenge (C-01..C-05): chosen apps stay locked. To open one, the user breathes for
 * [BREATH_SECONDS] seconds on the unlock screen (leaving the screen starts the count again), then unlocks
 * that app for one of [UNLOCK_OPTIONS].
 */
object Challenge {
    /** Suggested when a challenge starts: package name to the name shown even when the app is not installed. */
    val DEFAULT_APPS: Map<String, String> = linkedMapOf(
        "com.facebook.katana" to "Facebook",
        "com.instagram.android" to "Instagram",
        "com.google.android.youtube" to "YouTube",
    )

    const val BREATH_SECONDS = 30

    /** Unlock lengths in minutes: 15 minutes, 1 hour, 1 day. */
    val UNLOCK_OPTIONS: List<Int> = listOf(15, 60, 24 * 60)
    const val DEFAULT_UNLOCK_MINUTES = 15

    fun unlockUntil(nowMs: Long, minutes: Int): Long {
        require(minutes > 0) { "Pick how long to unlock." }
        return nowMs + minutes * 60_000L
    }

    /** True when [packageName] is in the challenge and has no unlock running at [nowMs]. */
    fun isLocked(packageName: String, challenge: Set<String>, unlockedUntilMs: Map<String, Long>, nowMs: Long): Boolean =
        packageName in challenge && (unlockedUntilMs[packageName] ?: 0L) <= nowMs

    /**
     * A locked app can leave the challenge only after it was unlocked (so after the breathing), except an app
     * that is not installed, which locks nothing.
     */
    fun canRemove(packageName: String, installed: Boolean, unlockedUntilMs: Map<String, Long>, nowMs: Long): Boolean =
        !installed || (unlockedUntilMs[packageName] ?: 0L) > nowMs

    /** Day 1 is the day the challenge started. */
    fun dayNumber(startedAtMs: Long, nowMs: Long, zone: java.time.ZoneId): Int {
        val start = java.time.Instant.ofEpochMilli(startedAtMs).atZone(zone).toLocalDate()
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return (java.time.temporal.ChronoUnit.DAYS.between(start, today) + 1).toInt().coerceAtLeast(1)
    }

    /** One second of the breathing count: it stops at 0. Leaving the screen restarts it at [BREATH_SECONDS]. */
    fun breathTick(remaining: Int): Int = (remaining - 1).coerceAtLeast(0)

    /** Emergency unlocks a day the user can choose from in Settings (C-06, C-07); 0 turns them off. */
    val EMERGENCY_OPTIONS: List<Int> = listOf(0, 1, 2, 3, 5)
    const val DEFAULT_EMERGENCY_PER_DAY = 2

    /** Emergency unlocks left today: one use per emergency unlock, even when it opens all apps. */
    fun emergencyLeft(usedToday: Int, allowedPerDay: Int): Int = (allowedPerDay - usedToday).coerceAtLeast(0)

    /**
     * The apps one unlock opens (C-08): just [packageName], or with [all] every challenge app that is locked
     * at [nowMs] (plus [packageName] itself).
     */
    fun unlockTargets(
        packageName: String,
        all: Boolean,
        challenge: Set<String>,
        unlockedUntilMs: Map<String, Long>,
        nowMs: Long,
    ): Set<String> {
        if (!all) return setOf(packageName)
        return challenge.filter { isLocked(it, challenge, unlockedUntilMs, nowMs) }.toSet() + packageName
    }
}

/** What the user chose on the unlock screen (C-04, C-06, C-08). */
data class UnlockChoice(val minutes: Int, val all: Boolean, val emergency: Boolean)
