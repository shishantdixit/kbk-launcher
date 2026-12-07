package com.kbk.launcher.rules

import com.kbk.launcher.rules.UsageEventType.BACKGROUND
import com.kbk.launcher.rules.UsageEventType.FOREGROUND
import com.kbk.launcher.rules.UsageEventType.SCREEN_OFF
import com.kbk.launcher.rules.UsageEventType.UNLOCK
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UsageCalculatorTest {
    private val min = 60_000L
    private fun fg(pkg: String, at: Long) = UsageEvent(pkg, FOREGROUND, at)
    private fun bg(pkg: String, at: Long) = UsageEvent(pkg, BACKGROUND, at)

    @Test
    fun `counts time between foreground and background`() {
        val usage = UsageCalculator.compute(listOf(fg("insta", 10 * min), bg("insta", 25 * min)), 0, 100 * min)
        assertEquals(15 * min, usage.apps.getValue("insta").foregroundMs)
        assertEquals(1, usage.apps.getValue("insta").opens)
    }

    @Test
    fun `switching apps closes the previous one`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), fg("b", 5 * min), bg("b", 7 * min)), 0, 100 * min)
        assertEquals(5 * min, usage.apps.getValue("a").foregroundMs)
        assertEquals(2 * min, usage.apps.getValue("b").foregroundMs)
        assertEquals(7 * min, usage.totalMs)
    }

    @Test
    fun `screen off ends the session`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), UsageEvent(null, SCREEN_OFF, 3 * min)), 0, 100 * min)
        assertEquals(3 * min, usage.apps.getValue("a").foregroundMs)
    }

    @Test
    fun `app still open is counted until now`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 90 * min)), 0, 100 * min)
        assertEquals(10 * min, usage.apps.getValue("a").foregroundMs)
    }

    @Test
    fun `time before the window is clipped and not an open`() {
        val usage = UsageCalculator.compute(listOf(fg("a", -10 * min), bg("a", 5 * min)), 0, 100 * min)
        assertEquals(5 * min, usage.apps.getValue("a").foregroundMs)
        assertEquals(0, usage.apps.getValue("a").opens)
    }

    @Test
    fun `ignored apps end sessions but are not counted`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), fg("launcher", 4 * min), fg("a", 10 * min)), 0, 12 * min, setOf("launcher"))
        assertEquals(6 * min, usage.apps.getValue("a").foregroundMs)
        assertEquals(2, usage.apps.getValue("a").opens)
        assertNull(usage.apps["launcher"])
    }

    @Test
    fun `repeated foreground of the same app is one open`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), fg("a", 2 * min), bg("a", 4 * min)), 0, 100 * min)
        assertEquals(1, usage.apps.getValue("a").opens)
        assertEquals(4 * min, usage.apps.getValue("a").foregroundMs)
    }

    @Test
    fun `background of another app does not end the current one`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), fg("b", 2 * min), bg("a", 3 * min), bg("b", 6 * min)), 0, 100 * min)
        assertEquals(4 * min, usage.apps.getValue("b").foregroundMs)
    }

    @Test
    fun `unlocks and first pickup count only inside the window`() {
        val events = listOf(UsageEvent(null, UNLOCK, -5 * min), UsageEvent(null, UNLOCK, 7 * min), UsageEvent(null, UNLOCK, 30 * min))
        val usage = UsageCalculator.compute(events, 0, 100 * min)
        assertEquals(2, usage.unlocks)
        assertEquals(7 * min, usage.firstPickupMs)
    }

    @Test
    fun `events after the window end are ignored`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 50 * min), bg("a", 150 * min)), 0, 100 * min)
        assertEquals(50 * min, usage.apps.getValue("a").foregroundMs)
    }

    @Test
    fun `top apps are sorted by time`() {
        val usage = UsageCalculator.compute(listOf(fg("a", 0), fg("b", 1 * min), fg("c", 10 * min), bg("c", 11 * min)), 0, 100 * min)
        assertEquals(listOf("b", "a", "c"), usage.topApps().map { it.packageName })
    }

    @Test
    fun `moving between screens of one app is one open`() {
        val events = listOf(fg("a", 0), bg("a", 60_000), fg("a", 60_500), bg("a", 120_000), fg("a", 10 * min))
        val usage = UsageCalculator.compute(events, 0, 11 * min)
        assertEquals(2, usage.apps.getValue("a").opens)
        assertEquals(60_000L + 59_500L + min, usage.apps.getValue("a").foregroundMs)
    }
}
