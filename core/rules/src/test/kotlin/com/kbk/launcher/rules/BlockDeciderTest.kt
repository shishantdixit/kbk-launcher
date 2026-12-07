package com.kbk.launcher.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BlockDeciderTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val min = 60_000L

    // Monday 24 Nov 2025 is not used; 2026-11-23 is a Monday.
    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 11, day, h, m, 0, 0, zone)
    private fun ms(t: ZonedDateTime) = t.toInstant().toEpochMilli()

    private fun state(
        limits: List<LimitRule> = emptyList(),
        schedules: List<ScheduleRule> = emptyList(),
        focus: FocusSession? = null,
        pause: PauseSettings = PauseSettings(emptySet()),
        extensionMinutes: Map<String, Int> = emptyMap(),
        extensionCount: Int = 0,
        lastOpened: Map<String, Long> = emptyMap(),
    ) = BlockState(
        limits, schedules, focus, pause, ExtensionSettings(minutes = 5, maxPerDay = 3),
        extensionMinutes, extensionCount, lastOpened, setOf("com.android.settings"),
    )

    private fun used(vararg pairs: Pair<String, Long>) =
        DayUsage(pairs.associate { (p, t) -> p to AppUsage(p, t, 1) }, 0, null)

    private val insta = LimitRule("l1", "Social", setOf("insta", "yt"), limitMinutes = 30)

    @Test
    fun `allows an app with no rules`() {
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 12), DayUsage.EMPTY, state()))
    }

    @Test
    fun `allows under the limit and blocks once the group total reaches it`() {
        val s = state(limits = listOf(insta))
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 12), used("insta" to 29 * min), s))
        val d = BlockDecider.decide("insta", at(23, 12), used("insta" to 20 * min, "yt" to 10 * min), s) as Decision.Block
        assertEquals(BlockReason.LIMIT, d.reason)
        assertEquals(ms(at(24, 0)), d.unlockAtMs)
        assertTrue(d.canExtend)
        assertEquals("l1", d.ruleId)
    }

    @Test
    fun `extensions add the minutes taken`() {
        val s = state(limits = listOf(insta), extensionMinutes = mapOf("l1" to 5), extensionCount = 1)
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 12), used("insta" to 34 * min), s))
        assertTrue(BlockDecider.decide("insta", at(23, 12), used("insta" to 35 * min), s) is Decision.Block)
    }

    @Test
    fun `no extension after the daily cap or on a strict limit`() {
        val capped = state(limits = listOf(insta), extensionMinutes = mapOf("l1" to 15), extensionCount = 3)
        assertFalse((BlockDecider.decide("insta", at(23, 12), used("insta" to 60 * min), capped) as Decision.Block).canExtend)
        val strict = state(limits = listOf(insta.copy(strict = true)))
        assertFalse((BlockDecider.decide("insta", at(23, 12), used("insta" to 60 * min), strict) as Decision.Block).canExtend)
    }

    @Test
    fun `disabled limit does nothing`() {
        val s = state(limits = listOf(insta.copy(enabled = false)))
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 12), used("insta" to 99 * min), s))
    }

    @Test
    fun `schedule blocks inside its window on its days`() {
        val rule = ScheduleRule("s1", "Work", setOf("insta"), LocalTime.of(9, 0), LocalTime.of(17, 0), setOf(DayOfWeek.MONDAY))
        val s = state(schedules = listOf(rule))
        val d = BlockDecider.decide("insta", at(23, 10), DayUsage.EMPTY, s) as Decision.Block
        assertEquals(BlockReason.SCHEDULE, d.reason)
        assertEquals(ms(at(23, 17)), d.unlockAtMs)
        assertFalse(d.canExtend)
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 17), DayUsage.EMPTY, s))
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(24, 10), DayUsage.EMPTY, s))
    }

    @Test
    fun `night schedule passes midnight and belongs to its start day`() {
        val rule = ScheduleRule("s2", "Night", setOf("insta"), LocalTime.of(23, 0), LocalTime.of(7, 0), setOf(DayOfWeek.MONDAY))
        assertEquals(ms(at(24, 7)), rule.activeUntil(at(23, 23, 30))?.toInstant()?.toEpochMilli())
        assertEquals(ms(at(24, 7)), rule.activeUntil(at(24, 6, 59))?.toInstant()?.toEpochMilli())
        assertEquals(null, rule.activeUntil(at(24, 7)))
        assertEquals(null, rule.activeUntil(at(24, 23, 30))) // Tuesday night is not in the days
        assertEquals(null, rule.activeUntil(at(23, 6, 0))) // Monday early morning belongs to Sunday
    }

    @Test
    fun `same start and end means the whole day`() {
        val rule = ScheduleRule("s3", "All day", setOf("insta"), LocalTime.of(0, 0), LocalTime.of(0, 0), setOf(DayOfWeek.MONDAY))
        assertEquals(ms(at(24, 0)), rule.activeUntil(at(23, 15))?.toInstant()?.toEpochMilli())
        assertEquals(null, rule.activeUntil(at(24, 15)))
    }

    @Test
    fun `focus session blocks its apps until it ends and wins over other rules`() {
        val focus = FocusSession("f", setOf("insta"), ms(at(23, 10)), ms(at(23, 11)), strict = true)
        val s = state(limits = listOf(insta), focus = focus)
        val d = BlockDecider.decide("insta", at(23, 10, 30), used("insta" to 99 * min), s) as Decision.Block
        assertEquals(BlockReason.FOCUS, d.reason)
        assertEquals(ms(at(23, 11)), d.unlockAtMs)
        assertEquals(BlockReason.LIMIT, (BlockDecider.decide("insta", at(23, 11), used("insta" to 99 * min), s) as Decision.Block).reason)
    }

    @Test
    fun `focus ended early stops blocking`() {
        val focus = FocusSession("f", setOf("insta"), ms(at(23, 10)), ms(at(23, 11)), strict = false, endedAtMs = ms(at(23, 10, 5)))
        assertEquals(Decision.Allow, BlockDecider.decide("insta", at(23, 10, 30), DayUsage.EMPTY, state(focus = focus)))
    }

    @Test
    fun `pause shows unless the user opened anyway within the skip window`() {
        val pause = PauseSettings(setOf("insta"), seconds = 10, skipWindowMinutes = 10)
        val now = at(23, 12)
        assertEquals(Decision.Pause(10), BlockDecider.decide("insta", now, DayUsage.EMPTY, state(pause = pause)))
        val recent = state(pause = pause, lastOpened = mapOf("insta" to ms(now) - 9 * min))
        assertEquals(Decision.Allow, BlockDecider.decide("insta", now, DayUsage.EMPTY, recent))
        val old = state(pause = pause, lastOpened = mapOf("insta" to ms(now) - 10 * min))
        assertEquals(Decision.Pause(10), BlockDecider.decide("insta", now, DayUsage.EMPTY, old))
    }

    @Test
    fun `block wins over pause`() {
        val s = state(limits = listOf(insta), pause = PauseSettings(setOf("insta")))
        assertTrue(BlockDecider.decide("insta", at(23, 12), used("insta" to 30 * min), s) is Decision.Block)
    }

    @Test
    fun `settings are guarded only while something strict runs`() {
        val focus = FocusSession("f", setOf("insta"), ms(at(23, 10)), ms(at(23, 11)), strict = true)
        val d = BlockDecider.decide("com.android.settings", at(23, 10, 30), DayUsage.EMPTY, state(focus = focus)) as Decision.Block
        assertEquals(BlockReason.STRICT_GUARD, d.reason)
        assertEquals(Decision.Allow, BlockDecider.decide("com.android.settings", at(23, 11), DayUsage.EMPTY, state(focus = focus)))
        val relaxed = focus.copy(strict = false)
        assertEquals(Decision.Allow, BlockDecider.decide("com.android.settings", at(23, 10, 30), DayUsage.EMPTY, state(focus = relaxed)))
    }

    @Test
    fun `strict schedule locks itself while active`() {
        val rule = ScheduleRule("s", "Night", setOf("insta"), LocalTime.of(23, 0), LocalTime.of(7, 0), DayOfWeek.entries.toSet(), strict = true)
        assertTrue(BlockDecider.isLocked(rule, at(23, 23, 30)))
        assertFalse(BlockDecider.isLocked(rule, at(23, 12)))
        assertFalse(BlockDecider.isLocked(rule.copy(strict = false), at(23, 23, 30)))
        assertEquals(ms(at(24, 7)), BlockDecider.strictUntil(at(23, 23, 30), state(schedules = listOf(rule))))
    }

    @Test
    fun `strict limit locks once reached`() {
        val rule = insta.copy(strict = true)
        val s = state(limits = listOf(rule))
        assertFalse(BlockDecider.isLocked(rule, used("insta" to 10 * min), s))
        assertTrue(BlockDecider.isLocked(rule, used("insta" to 30 * min), s))
    }

    @Test
    fun `focused time stops at the earlier of end and now`() {
        val f = FocusSession("f", emptySet(), 0, 60 * min, strict = false)
        assertEquals(30 * min, f.focusedMs(30 * min))
        assertEquals(60 * min, f.focusedMs(90 * min))
        assertEquals(10 * min, f.copy(endedAtMs = 10 * min).focusedMs(90 * min))
    }
}
