package com.kbk.launcher.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LauncherRulesTest {
    private val id: (String) -> String = { it }

    @Test
    fun `sections are A to Z with symbols and other scripts last`() {
        val s = LauncherRules.sections(listOf("zoom", "Camera", "2048", "calendar", "Éclair", "हिंदी", "Amazon"), id)
        assertEquals(listOf('A', 'C', 'E', 'Z', '#'), s.map { it.first })
        assertEquals(listOf("calendar", "Camera"), s[1].second)
        assertEquals(setOf("2048", "हिंदी"), s.last().second.toSet())
    }

    @Test
    fun `search ranks start of name, then start of a word, then anywhere`() {
        val apps = listOf("YouTube Music", "My Tube", "YouTube", "Tubeless", "Maps")
        assertEquals(listOf("Tubeless", "My Tube", "YouTube", "YouTube Music"), LauncherRules.search(apps, "tube", id))
        assertEquals(listOf("YouTube", "YouTube Music"), LauncherRules.search(apps, " you", id))
        assertEquals(emptyList<String>(), LauncherRules.search(apps, "  ", id))
        assertEquals(listOf("Éclair"), LauncherRules.search(listOf("Éclair"), "ecl", id))
    }

    @Test
    fun `alphabet strip maps a touch to a letter and stays in range`() {
        assertEquals(0, LauncherRules.letterIndexAt(0f, 270f))
        assertEquals(26, LauncherRules.letterIndexAt(269f, 270f))
        assertEquals(26, LauncherRules.letterIndexAt(999f, 270f))
        assertEquals(0, LauncherRules.letterIndexAt(-5f, 270f))
        assertEquals(6, LauncherRules.letterIndexAt(65f, 270f)) // G
    }

    @Test
    fun `wave grows letters near the thumb only`() {
        assertEquals(1f, LauncherRules.waveScale(6, null))
        assertEquals(2.05f, LauncherRules.waveScale(6, 6), 0.001f)
        assertEquals(1.35f, LauncherRules.waveScale(8, 6), 0.001f)
        assertEquals(1f, LauncherRules.waveScale(9, 6))
        assertEquals(0f, LauncherRules.waveShift(10, 6))
    }

    @Test
    fun `favourites default to installed apps, at most six, and edits keep the limit`() {
        val installed = setOf("a", "b", "c", "d", "e", "f", "g")
        assertEquals(listOf("a", "c"), LauncherRules.favourites(null, installed, listOf("a", "x", "c")))
        assertEquals(listOf("b"), LauncherRules.favourites(listOf("b", "gone"), installed, listOf("a")))
        assertEquals(6, LauncherRules.favourites(installed.toList(), installed, emptyList()).size)
        val six = listOf("a", "b", "c", "d", "e", "f")
        assertEquals(six, LauncherRules.addFavourite(six, "g"))
        assertEquals(listOf("a", "b"), LauncherRules.addFavourite(listOf("a"), "b"))
        assertEquals(listOf("b", "a", "c"), LauncherRules.moveFavourite(listOf("a", "b", "c"), "b", -1))
        assertEquals(listOf("a", "b", "c"), LauncherRules.moveFavourite(listOf("a", "b", "c"), "c", 1))
        assertEquals(listOf("a", "c"), LauncherRules.removeFavourite(listOf("a", "b", "c"), "b"))
    }

    @Test
    fun `status shows lock, block reason or time left`() {
        val now = 1_000_000L
        val lock = Decision.Block(BlockReason.CHALLENGE, "x", 0, false)
        assertEquals(LauncherStatus.Locked, LauncherRules.statusOf("i", lock, setOf("i"), emptyMap(), now))
        val night = Decision.Block(BlockReason.SCHEDULE, "Bedtime", 0, false)
        assertEquals(LauncherStatus.Blocked(BlockReason.SCHEDULE, "Bedtime"), LauncherRules.statusOf("i", night, setOf("i"), emptyMap(), now))
        assertEquals(LauncherStatus.Unlocked(12), LauncherRules.statusOf("i", Decision.Allow, setOf("i"), mapOf("i" to now + 11 * 60_000 + 1), now))
        assertEquals(LauncherStatus.Unlocked(1), LauncherRules.statusOf("i", Decision.Allow, setOf("i"), mapOf("i" to now + 5_000), now))
        assertEquals(LauncherStatus.Open, LauncherRules.statusOf("w", Decision.Allow, setOf("i"), emptyMap(), now))
        assertEquals(LauncherStatus.Open, LauncherRules.statusOf("w", Decision.Pause(10), emptySet(), emptyMap(), now))
    }

    @Test
    fun `locked apps and strict mode block uninstall`() {
        assertTrue(LauncherRules.canUninstall(LauncherStatus.Open, strictRunning = false))
        assertTrue(LauncherRules.canUninstall(LauncherStatus.Unlocked(5), strictRunning = false))
        assertFalse(LauncherRules.canUninstall(LauncherStatus.Locked, strictRunning = false))
        assertFalse(LauncherRules.canUninstall(LauncherStatus.Blocked(BlockReason.FOCUS, "Focus"), false))
        assertFalse(LauncherRules.canUninstall(LauncherStatus.Open, strictRunning = true))
    }
}
