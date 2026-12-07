package com.kbk.launcher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.kbk.launcher.rules.DayUsage
import com.kbk.launcher.rules.UsageCalculator
import com.kbk.launcher.rules.UsageEvent
import com.kbk.launcher.rules.UsageEventType
import com.kbk.launcher.rules.startMs
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads Android's usage events (T-01). Time is computed from events rather than queryUsageStats, whose
 * daily buckets are inaccurate on many phones.
 */
class UsageReader(context: Context, private val ignored: () -> Set<String>) {
    private val manager = context.getSystemService(UsageStatsManager::class.java)

    fun events(fromMs: Long, untilMs: Long): List<UsageEvent> {
        val result = ArrayList<UsageEvent>()
        val stream = manager.queryEvents(fromMs, untilMs) ?: return result
        val e = UsageEvents.Event()
        while (stream.hasNextEvent()) {
            stream.getNextEvent(e)
            val type = when (e.eventType) {
                EVENT_RESUMED -> UsageEventType.FOREGROUND
                EVENT_PAUSED -> UsageEventType.BACKGROUND
                EVENT_SCREEN_OFF, EVENT_SHUTDOWN -> UsageEventType.SCREEN_OFF
                EVENT_KEYGUARD_HIDDEN -> UsageEventType.UNLOCK
                else -> null
            } ?: continue
            result += UsageEvent(e.packageName, type, e.timeStamp)
        }
        return result
    }

    /** Usage for [date] up to [nowMs] (the whole day when it is over). */
    fun day(date: LocalDate, zone: ZoneId, nowMs: Long): DayUsage {
        val from = date.startMs(zone)
        val until = minOf(date.plusDays(1).startMs(zone), nowMs)
        if (until <= from) return DayUsage.EMPTY
        return UsageCalculator.compute(events(from - LOOKBACK_MS, until), from, until, ignored())
    }

    private companion object {
        // Raw values: the named constants differ by API level and some are deprecated.
        const val EVENT_RESUMED = 1 // MOVE_TO_FOREGROUND / ACTIVITY_RESUMED
        const val EVENT_PAUSED = 2 // MOVE_TO_BACKGROUND / ACTIVITY_PAUSED
        const val EVENT_SCREEN_OFF = 16 // SCREEN_NON_INTERACTIVE (API 28)
        const val EVENT_KEYGUARD_HIDDEN = 18 // API 28
        const val EVENT_SHUTDOWN = 26 // DEVICE_SHUTDOWN (API 29)

        /** An app opened before midnight is still counted from midnight. */
        const val LOOKBACK_MS = 3 * 3_600_000L
    }
}
