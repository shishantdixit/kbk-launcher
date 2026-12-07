package com.kbk.launcher.rules

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** A daily time limit shared by a group of apps (B-02). */
data class LimitRule(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val limitMinutes: Int,
    val strict: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * Blocks apps between [start] and [end] on [days] (B-03). The window may pass midnight; [days] are the
 * days it starts on. Start equal to end means the whole day.
 */
data class ScheduleRule(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val start: LocalTime,
    val end: LocalTime,
    val days: Set<DayOfWeek>,
    val strict: Boolean = false,
    val enabled: Boolean = true,
) {
    /** When the window containing [now] ends, or null if the schedule is not active at [now]. */
    fun activeUntil(now: ZonedDateTime): ZonedDateTime? {
        if (!enabled || days.isEmpty()) return null
        val today = now.toLocalDate()
        val time = now.toLocalTime()
        return when {
            start == end ->
                if (now.dayOfWeek in days) today.plusDays(1).atStartOfDay(now.zone) else null
            start < end ->
                if (now.dayOfWeek in days && time >= start && time < end) end.atDate(today).atZone(now.zone) else null
            else -> when {
                time >= start && now.dayOfWeek in days -> end.atDate(today.plusDays(1)).atZone(now.zone)
                time < end && now.dayOfWeek.minus(1) in days -> end.atDate(today).atZone(now.zone)
                else -> null
            }
        }
    }

    fun isActive(now: ZonedDateTime): Boolean = activeUntil(now) != null
}

/** A focus session blocks its apps until [plannedEndMs] unless it was ended early (B-04). */
data class FocusSession(
    val id: String,
    val packages: Set<String>,
    val startedAtMs: Long,
    val plannedEndMs: Long,
    val strict: Boolean,
    val endedAtMs: Long? = null,
) {
    fun isActive(nowMs: Long): Boolean = endedAtMs == null && nowMs in startedAtMs until plannedEndMs

    /** Minutes actually focused, for badges and stats. */
    fun focusedMs(nowMs: Long): Long = (minOf(endedAtMs ?: plannedEndMs, nowMs, plannedEndMs) - startedAtMs).coerceAtLeast(0)
}

data class PauseSettings(
    val packages: Set<String>,
    val seconds: Int = 10,
    val skipWindowMinutes: Int = 10,
)

data class ExtensionSettings(val minutes: Int = 5, val maxPerDay: Int = 3)

enum class BlockReason { FOCUS, SCHEDULE, LIMIT, CHALLENGE, STRICT_GUARD }

sealed interface Decision {
    data object Allow : Decision

    /** Show the pause screen (P-01) before the app. */
    data class Pause(val seconds: Int) : Decision

    /**
     * Show the block screen (B-05). [ruleId] is the limit to extend when [canExtend].
     * [usedMs] / [limitMs] are set for limits.
     */
    data class Block(
        val reason: BlockReason,
        val ruleName: String,
        val unlockAtMs: Long,
        val canExtend: Boolean,
        val ruleId: String? = null,
        val usedMs: Long = 0,
        val limitMs: Long = 0,
    ) : Decision
}

/** Everything the decider needs to know about today, gathered by the app. */
data class BlockState(
    val limits: List<LimitRule>,
    val schedules: List<ScheduleRule>,
    val focus: FocusSession?,
    val pause: PauseSettings,
    val extensions: ExtensionSettings,
    /** Extra minutes taken today per limit rule id (as stored, so changing the setting later does not add more). */
    val extensionMinutesToday: Map<String, Int>,
    /** How many extensions were taken today, for the daily cap. */
    val extensionsTodayTotal: Int,
    /** When the user last chose "Open anyway" per package. */
    val lastOpenedAnywayMs: Map<String, Long>,
    /** Packages that are part of the strict-mode guard (Settings, package installer). */
    val guardPackages: Set<String>,
    /** Apps locked by the challenge (C-01). */
    val challenge: Set<String> = emptySet(),
    /** Until when each challenge app is unlocked (C-04). */
    val unlockedUntilMs: Map<String, Long> = emptyMap(),
)

object BlockDecider {
    /**
     * Decides what happens when [packageName] is in front at [now]. Order: focus, schedule, daily limit,
     * challenge lock, strict guard, then pause. An unlocked challenge app gets no pause on top: the user
     * already breathed for it. [today] is today's usage so far.
     */
    fun decide(packageName: String, now: ZonedDateTime, today: DayUsage, state: BlockState): Decision {
        val nowMs = now.toInstant().toEpochMilli()

        state.focus?.takeIf { it.isActive(nowMs) && packageName in it.packages }?.let {
            return Decision.Block(BlockReason.FOCUS, "Focus session", it.plannedEndMs, canExtend = false)
        }

        state.schedules
            .filter { it.enabled && packageName in it.packages }
            .mapNotNull { rule -> rule.activeUntil(now)?.let { rule to it } }
            .maxByOrNull { it.second }
            ?.let { (rule, until) ->
                return Decision.Block(BlockReason.SCHEDULE, rule.name, until.toInstant().toEpochMilli(), canExtend = false)
            }

        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        state.limits.filter { it.enabled && packageName in it.packages }.forEach { rule ->
            val used = today.usageOf(rule.packages)
            val allowed = allowedMs(rule, state)
            if (used >= allowed) {
                val canExtend = !rule.strict && state.extensionsTodayTotal < state.extensions.maxPerDay
                return Decision.Block(BlockReason.LIMIT, rule.name, midnight, canExtend, rule.id, used, allowed)
            }
        }

        if (packageName in state.challenge) {
            return if (Challenge.isLocked(packageName, state.challenge, state.unlockedUntilMs, nowMs)) {
                Decision.Block(BlockReason.CHALLENGE, "KBK Detox challenge", unlockAtMs = 0, canExtend = false)
            } else {
                Decision.Allow
            }
        }

        if (packageName in state.guardPackages) {
            strictUntil(now, state)?.let {
                return Decision.Block(BlockReason.STRICT_GUARD, "Strict mode", it, canExtend = false)
            }
        }

        if (packageName in state.pause.packages) {
            val last = state.lastOpenedAnywayMs[packageName]
            val skipMs = state.pause.skipWindowMinutes * 60_000L
            if (last == null || nowMs - last >= skipMs) return Decision.Pause(state.pause.seconds)
        }
        return Decision.Allow
    }

    /** Today's allowance for a limit, including extensions taken. */
    fun allowedMs(rule: LimitRule, state: BlockState): Long =
        (rule.limitMinutes + (state.extensionMinutesToday[rule.id] ?: 0)) * 60_000L

    /**
     * When strict mode ends, or null when nothing strict is running. Strict is on while a strict focus
     * session or a strict schedule is active (B-07).
     */
    fun strictUntil(now: ZonedDateTime, state: BlockState): Long? {
        val nowMs = now.toInstant().toEpochMilli()
        val ends = buildList {
            state.focus?.takeIf { it.strict && it.isActive(nowMs) }?.let { add(it.plannedEndMs) }
            state.schedules.filter { it.strict && it.enabled }.forEach { rule ->
                rule.activeUntil(now)?.let { add(it.toInstant().toEpochMilli()) }
            }
        }
        return ends.maxOrNull()
    }

    /** A rule may not be edited, switched off or deleted while it is strict and active. */
    fun isLocked(rule: ScheduleRule, now: ZonedDateTime): Boolean = rule.strict && rule.isActive(now)

    /** A strict limit is locked for the rest of the day once it has been reached. */
    fun isLocked(rule: LimitRule, today: DayUsage, state: BlockState): Boolean =
        rule.strict && rule.enabled && today.usageOf(rule.packages) >= allowedMs(rule, state)
}

/** The start of [date] in epoch ms for the given zone. */
fun LocalDate.startMs(zone: java.time.ZoneId): Long = atStartOfDay(zone).toInstant().toEpochMilli()
