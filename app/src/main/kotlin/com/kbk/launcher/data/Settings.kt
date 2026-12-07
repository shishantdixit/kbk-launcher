package com.kbk.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Layouts (L-16): a calm list of names, or a grid of icons with category folders. */
enum class LauncherLayout { LIST, GRID }

data class Settings(
    val setupDone: Boolean = false,
    /** Apps locked until the user breathes for 30 seconds (C-01). */
    val lockedPackages: Set<String> = emptySet(),
    val lockStartedAtMs: Long = 0,
    val defaultUnlockMinutes: Int = 15,
    val emergencyUnlocksPerDay: Int = 2,
    val dailyGoalMinutes: Int = 180,
    val layout: LauncherLayout = LauncherLayout.LIST,
    val theme: String = "forest",
    /** Favourites in order; null until the user changes them. Grid uses the first five as the dock. */
    val favourites: List<String>? = null,
    val hidden: Set<String> = emptySet(),
    /** "package=CATEGORY" folder choices (L-16). */
    val categoryOverrides: Set<String> = emptySet(),
    /** 0 small, 1 medium, 2 large. */
    val textSize: Int = 1,
    val icons: Boolean = false,
    val greyscale: Boolean = true,
    val showUsage: Boolean = true,
    val dim: Boolean = true,
) {
    val lockRunning: Boolean get() = lockedPackages.isNotEmpty()
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "launcher_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val setupDone = booleanPreferencesKey("setup_done")
        val locked = stringSetPreferencesKey("locked_packages")
        val lockStarted = longPreferencesKey("lock_started_at_ms")
        val defaultUnlock = intPreferencesKey("default_unlock_minutes")
        val emergency = intPreferencesKey("emergency_unlocks_per_day")
        val goal = intPreferencesKey("daily_goal_minutes")
        val layout = stringPreferencesKey("layout")
        val theme = stringPreferencesKey("theme")
        val favourites = stringPreferencesKey("favourites")
        val hidden = stringSetPreferencesKey("hidden")
        val overrides = stringSetPreferencesKey("category_overrides")
        val textSize = intPreferencesKey("text_size")
        val icons = booleanPreferencesKey("icons")
        val greyscale = booleanPreferencesKey("greyscale")
        val showUsage = booleanPreferencesKey("show_usage")
        val dim = booleanPreferencesKey("dim")
    }

    private val d = Settings()

    private fun read(p: Preferences) = Settings(
        setupDone = p[Keys.setupDone] ?: d.setupDone,
        lockedPackages = p[Keys.locked] ?: d.lockedPackages,
        lockStartedAtMs = p[Keys.lockStarted] ?: d.lockStartedAtMs,
        defaultUnlockMinutes = p[Keys.defaultUnlock] ?: d.defaultUnlockMinutes,
        emergencyUnlocksPerDay = p[Keys.emergency] ?: d.emergencyUnlocksPerDay,
        dailyGoalMinutes = p[Keys.goal] ?: d.dailyGoalMinutes,
        layout = p[Keys.layout]?.let { v -> LauncherLayout.entries.firstOrNull { it.name == v } } ?: d.layout,
        theme = p[Keys.theme] ?: d.theme,
        favourites = p[Keys.favourites]?.split(',')?.filter { it.isNotBlank() },
        hidden = p[Keys.hidden] ?: d.hidden,
        categoryOverrides = p[Keys.overrides] ?: d.categoryOverrides,
        textSize = p[Keys.textSize] ?: d.textSize,
        icons = p[Keys.icons] ?: d.icons,
        greyscale = p[Keys.greyscale] ?: d.greyscale,
        showUsage = p[Keys.showUsage] ?: d.showUsage,
        dim = p[Keys.dim] ?: d.dim,
    )

    val settings: Flow<Settings> = context.dataStore.data.map(::read)

    suspend fun current(): Settings = settings.first()

    suspend fun update(transform: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val s = transform(read(p))
            p[Keys.setupDone] = s.setupDone
            p[Keys.locked] = s.lockedPackages
            p[Keys.lockStarted] = s.lockStartedAtMs
            p[Keys.defaultUnlock] = s.defaultUnlockMinutes
            p[Keys.emergency] = s.emergencyUnlocksPerDay
            p[Keys.goal] = s.dailyGoalMinutes
            p[Keys.layout] = s.layout.name
            p[Keys.theme] = s.theme
            val favourites = s.favourites
            if (favourites == null) p.remove(Keys.favourites) else p[Keys.favourites] = favourites.joinToString(",")
            p[Keys.hidden] = s.hidden
            p[Keys.overrides] = s.categoryOverrides
            p[Keys.textSize] = s.textSize
            p[Keys.icons] = s.icons
            p[Keys.greyscale] = s.greyscale
            p[Keys.showUsage] = s.showUsage
            p[Keys.dim] = s.dim
        }
    }
}
