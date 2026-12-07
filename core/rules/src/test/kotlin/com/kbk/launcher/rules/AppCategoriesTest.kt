package com.kbk.launcher.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppCategoriesTest {
    private fun cat(pkg: String, system: Int = AppCategories.CATEGORY_UNDEFINED, isSystem: Boolean = false, override: AppCategory? = null) =
        AppCategories.categorize(pkg, system, isSystem, override)

    @Test
    fun `well known apps go to their folder`() {
        assertEquals(AppCategory.CHAT, cat("com.whatsapp"))
        assertEquals(AppCategory.SOCIAL, cat("com.instagram.android"))
        assertEquals(AppCategory.VIDEOS, cat("com.google.android.youtube"))
        assertEquals(AppCategory.MONEY, cat("com.phonepe.app"))
        assertEquals(AppCategory.FOOD, cat("in.swiggy.android"))
        assertEquals(AppCategory.INTERNET, cat("com.android.chrome"))
    }

    @Test
    fun `package words, then the app's own category, then system apps`() {
        assertEquals(AppCategory.MONEY, cat("com.example.mybank"))
        assertEquals(AppCategory.GAMES, cat("com.studio.supergame"))
        assertEquals(AppCategory.MUSIC, cat("com.example.player", AppCategories.CATEGORY_AUDIO))
        assertEquals(AppCategory.TRAVEL, cat("com.example.go", AppCategories.CATEGORY_MAPS))
        assertEquals(AppCategory.TOOLS, cat("com.android.calculator2", isSystem = true))
        assertEquals(AppCategory.OTHER, cat("com.example.unknown"))
    }

    @Test
    fun `the user's choice wins`() {
        assertEquals(AppCategory.WORK, cat("com.whatsapp", override = AppCategory.WORK))
    }

    @Test
    fun `folders keep a fixed order, sort apps and skip empty ones`() {
        val apps = listOf("YouTube" to AppCategory.VIDEOS, "WhatsApp" to AppCategory.CHAT, "Calc" to AppCategory.OTHER, "Netflix" to AppCategory.VIDEOS)
        val folders = AppCategories.folders(apps, { it.second }, { it.first })
        assertEquals(listOf(AppCategory.CHAT, AppCategory.VIDEOS, AppCategory.OTHER), folders.map { it.first })
        assertEquals(listOf("Netflix", "YouTube"), folders[1].second.map { it.first })
    }

    @Test
    fun `overrides are stored as package=CATEGORY`() {
        var entries = AppCategories.withOverride(emptySet(), "com.whatsapp", AppCategory.WORK)
        entries = AppCategories.withOverride(entries + "broken", "com.a", AppCategory.GAMES)
        assertEquals(mapOf("com.whatsapp" to AppCategory.WORK, "com.a" to AppCategory.GAMES), AppCategories.parseOverrides(entries + "x=NOPE"))
        entries = AppCategories.withOverride(entries, "com.whatsapp", null)
        assertEquals(mapOf("com.a" to AppCategory.GAMES), AppCategories.parseOverrides(entries))
    }
}
