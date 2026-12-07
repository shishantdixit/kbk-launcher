package com.kbk.launcher.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ChallengeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = ZonedDateTime.of(2026, 11, 25, 12, 0, 0, 0, zone)
    private val nowMs = now.toInstant().toEpochMilli()
    private val min = 60_000L
    private val insta = "com.instagram.android"

    private fun state(
        challenge: Set<String> = setOf(insta),
        unlocked: Map<String, Long> = emptyMap(),
        limits: List<LimitRule> = emptyList(),
        schedules: List<ScheduleRule> = emptyList(),
        pause: Set<String> = emptySet(),
    ) = BlockState(
        limits, schedules, null, PauseSettings(pause), ExtensionSettings(), emptyMap(), 0, emptyMap(),
        setOf("com.android.settings"), challenge, unlocked,
    )

    @Test
    fun `defaults are Facebook, Instagram and YouTube`() {
        assertEquals(listOf("Facebook", "Instagram", "YouTube"), Challenge.DEFAULT_APPS.values.toList())
        assertEquals(listOf(15, 60, 1440), Challenge.UNLOCK_OPTIONS)
        assertEquals(15, Challenge.DEFAULT_UNLOCK_MINUTES)
        assertEquals(30, Challenge.BREATH_SECONDS)
    }

    @Test
    fun `challenge apps are locked until unlocked`() {
        val d = BlockDecider.decide(insta, now, DayUsage.EMPTY, state()) as Decision.Block
        assertEquals(BlockReason.CHALLENGE, d.reason)
        assertFalse(d.canExtend)
        assertEquals(Decision.Allow, BlockDecider.decide("com.whatsapp", now, DayUsage.EMPTY, state()))
    }

    @Test
    fun `an unlock opens the app until it ends`() {
        val s = state(unlocked = mapOf(insta to nowMs + 15 * min))
        assertEquals(Decision.Allow, BlockDecider.decide(insta, now, DayUsage.EMPTY, s))
        val later = now.plusMinutes(15)
        assertTrue(BlockDecider.decide(insta, later, DayUsage.EMPTY, s) is Decision.Block)
    }

    @Test
    fun `an unlocked app gets no pause on top, a locked one gets the lock not the pause`() {
        val unlocked = state(unlocked = mapOf(insta to nowMs + min), pause = setOf(insta))
        assertEquals(Decision.Allow, BlockDecider.decide(insta, now, DayUsage.EMPTY, unlocked))
        val locked = state(pause = setOf(insta))
        assertEquals(BlockReason.CHALLENGE, (BlockDecider.decide(insta, now, DayUsage.EMPTY, locked) as Decision.Block).reason)
    }

    @Test
    fun `unlocking does not lift a schedule or a used up limit`() {
        val night = ScheduleRule("s", "Work", setOf(insta), LocalTime.of(9, 0), LocalTime.of(17, 0), java.time.DayOfWeek.entries.toSet())
        val s = state(unlocked = mapOf(insta to nowMs + min), schedules = listOf(night))
        assertEquals(BlockReason.SCHEDULE, (BlockDecider.decide(insta, now, DayUsage.EMPTY, s) as Decision.Block).reason)
        val limit = LimitRule("l", "Social", setOf(insta), 10)
        val used = DayUsage(mapOf(insta to AppUsage(insta, 10 * min, 1)), 0, null)
        val s2 = state(unlocked = mapOf(insta to nowMs + min), limits = listOf(limit))
        assertEquals(BlockReason.LIMIT, (BlockDecider.decide(insta, now, used, s2) as Decision.Block).reason)
    }

    @Test
    fun `unlock lengths and locks`() {
        assertEquals(nowMs + 60 * min, Challenge.unlockUntil(nowMs, 60))
        assertThrows(IllegalArgumentException::class.java) { Challenge.unlockUntil(nowMs, 0) }
        assertTrue(Challenge.isLocked(insta, setOf(insta), emptyMap(), nowMs))
        assertTrue(Challenge.isLocked(insta, setOf(insta), mapOf(insta to nowMs), nowMs))
        assertFalse(Challenge.isLocked(insta, setOf(insta), mapOf(insta to nowMs + 1), nowMs))
        assertFalse(Challenge.isLocked(insta, emptySet(), emptyMap(), nowMs))
    }

    @Test
    fun `a locked app is removed only after an unlock, unless it is not installed`() {
        assertFalse(Challenge.canRemove(insta, installed = true, emptyMap(), nowMs))
        assertTrue(Challenge.canRemove(insta, installed = true, mapOf(insta to nowMs + min), nowMs))
        assertTrue(Challenge.canRemove(insta, installed = false, emptyMap(), nowMs))
    }

    @Test
    fun `day number starts at 1`() {
        val started = now.withHour(23).minusDays(2).toInstant().toEpochMilli()
        assertEquals(3, Challenge.dayNumber(started, nowMs, zone))
        assertEquals(1, Challenge.dayNumber(nowMs, nowMs, zone))
    }

    @Test
    fun `breathing counts down to zero and stops`() {
        var left = Challenge.BREATH_SECONDS
        repeat(29) { left = Challenge.breathTick(left) }
        assertEquals(1, left)
        left = Challenge.breathTick(left)
        assertEquals(0, left)
        assertEquals(0, Challenge.breathTick(left))
    }

    @Test
    fun `emergency unlocks left never go below zero`() {
        assertEquals(listOf(0, 1, 2, 3, 5), Challenge.EMERGENCY_OPTIONS)
        assertEquals(2, Challenge.DEFAULT_EMERGENCY_PER_DAY)
        assertEquals(2, Challenge.emergencyLeft(0, 2))
        assertEquals(1, Challenge.emergencyLeft(1, 2))
        assertEquals(0, Challenge.emergencyLeft(3, 2))
        assertEquals(0, Challenge.emergencyLeft(0, 0))
    }

    @Test
    fun `unlock one app or every locked app`() {
        val yt = "com.google.android.youtube"
        val fb = "com.facebook.katana"
        val challenge = setOf(insta, yt, fb)
        val unlocked = mapOf(yt to nowMs + min) // already open
        assertEquals(setOf(insta), Challenge.unlockTargets(insta, all = false, challenge, unlocked, nowMs))
        assertEquals(setOf(insta, fb), Challenge.unlockTargets(insta, all = true, challenge, unlocked, nowMs))
        assertEquals(setOf(insta, yt, fb), Challenge.unlockTargets(insta, all = true, challenge, emptyMap(), nowMs))
    }
}
