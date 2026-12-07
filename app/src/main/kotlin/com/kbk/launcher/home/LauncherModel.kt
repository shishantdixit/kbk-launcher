package com.kbk.launcher.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kbk.launcher.container
import com.kbk.launcher.data.LauncherApp
import com.kbk.launcher.data.Settings
import com.kbk.launcher.rules.AppCategories
import com.kbk.launcher.rules.AppCategory
import com.kbk.launcher.rules.BlockDecider
import com.kbk.launcher.rules.Challenge
import com.kbk.launcher.rules.DayUsage
import com.kbk.launcher.rules.Decision
import com.kbk.launcher.rules.LauncherRules
import com.kbk.launcher.rules.LauncherStatus
import com.kbk.launcher.rules.UnlockChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/** One app as the launcher shows it: lock status, today's time and folder (L-08, L-09, L-16). */
data class LauncherRow(
    val app: LauncherApp,
    val status: LauncherStatus,
    val decision: Decision,
    val usageMs: Long,
    val category: AppCategory,
)

data class LauncherState(
    val rows: List<LauncherRow>,
    val hiddenRows: List<LauncherRow>,
    val favourites: List<LauncherRow>,
    val settings: Settings,
    val todayMs: Long?,
    val lockDay: Int?,
    val unlocksToday: Int,
    val emergencyLeft: Int,
)

/** Loads apps, lock state and usage, one load at a time, and refreshes every 30 seconds while visible. */
class LauncherModel(private val application: Application) : ViewModel() {
    private val c = application.container
    val catalog = c.catalog
    private val _state = MutableStateFlow<LauncherState?>(null)
    val state: StateFlow<LauncherState?> = _state
    private var ticker: Job? = null
    private var defaults: List<String>? = null
    private val reloads = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        viewModelScope.launch { reloads.collectLatest { _state.value = load() } }
        viewModelScope.launch { c.settings.settings.collect { refresh() } }
        viewModelScope.launch { catalog.changes().collect { refresh() } }
    }

    fun onVisible() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                refresh()
                delay(30_000)
            }
        }
    }

    fun onHidden() {
        ticker?.cancel()
    }

    fun refresh() {
        reloads.tryEmit(Unit)
    }

    private suspend fun load(): LauncherState = withContext(Dispatchers.IO) {
        val settings = c.settings.current()
        val now = ZonedDateTime.now(c.clock)
        val nowMs = now.toInstant().toEpochMilli()
        val lockState = c.locks.state(now)
        val usage = catalog.hasUsageAccess()
        val today = if (usage) c.usage.day(now.toLocalDate(), now.zone, nowMs) else DayUsage.EMPTY
        val overrides = AppCategories.parseOverrides(settings.categoryOverrides)
        val rows = LauncherRules.sorted(catalog.apps()) { it.label }.map { app ->
            // Rules are per package, so a cloned or work copy of a locked app is locked too.
            val decision = BlockDecider.decide(app.packageName, now, today, lockState)
            val status = LauncherRules.statusOf(app.packageName, decision, lockState.challenge, lockState.unlockedUntilMs, nowMs)
            LauncherRow(app, status, decision, if (app.work) 0 else today.apps[app.packageName]?.foregroundMs ?: 0, catalog.category(app, overrides))
        }
        val main = rows.filter { !it.app.work }
        val installed = main.map { it.app.packageName }.toSet()
        val defaultList = defaults ?: catalog.defaultFavourites().also { defaults = it }
        val favourites = LauncherRules.favourites(settings.favourites, installed, defaultList)
            .mapNotNull { pkg -> main.firstOrNull { it.app.packageName == pkg } }
        // Icons first for what Home shows, then the rest, so nothing pops in while scrolling.
        catalog.warmIcons(favourites.map { it.app.packageName } + main.map { it.app.packageName })
        LauncherState(
            rows = rows.filter { it.app.packageName !in settings.hidden },
            hiddenRows = rows.filter { it.app.packageName in settings.hidden },
            favourites = favourites,
            settings = settings,
            todayMs = if (usage) today.totalMs else null,
            lockDay = if (settings.lockRunning) Challenge.dayNumber(settings.lockStartedAtMs, nowMs, c.clock.zone) else null,
            unlocksToday = c.locks.unlocksToday(),
            emergencyLeft = c.locks.emergencyLeft(),
        )
    }

    fun update(transform: (Settings) -> Settings) {
        viewModelScope.launch { c.settings.update(transform) }
    }

    /** Changes favourites inside the settings transaction, so quick taps never undo each other. */
    fun setFavourites(transform: (List<String>) -> List<String>) {
        val installed = _state.value?.rows?.filter { !it.app.work }?.map { it.app.packageName }?.toSet() ?: return
        val defaultList = defaults ?: return
        update { s -> s.copy(favourites = transform(LauncherRules.favourites(s.favourites, installed, defaultList))) }
    }

    fun moveTo(pkg: String, category: AppCategory?) =
        update { it.copy(categoryOverrides = AppCategories.withOverride(it.categoryOverrides, pkg, category)) }

    suspend fun setLocked(packages: Set<String>) {
        c.locks.setLocked(packages)
        refresh()
    }

    suspend fun unlock(pkg: String, choice: UnlockChoice) {
        c.locks.unlock(pkg, choice)
        refresh()
    }

    suspend fun lockNow(pkg: String) {
        c.locks.lockNow(pkg)
        refresh()
    }

    suspend fun endLock() {
        c.locks.endLock()
        refresh()
    }

    /** The row as the rules see it right now, so a tap never acts on a status that has just run out. */
    suspend fun fresh(row: LauncherRow): LauncherRow = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now(c.clock)
        val lockState = c.locks.state(now)
        val decision = BlockDecider.decide(row.app.packageName, now, DayUsage.EMPTY, lockState)
        val status = LauncherRules.statusOf(row.app.packageName, decision, lockState.challenge, lockState.unlockedUntilMs, now.toInstant().toEpochMilli())
        row.copy(status = status, decision = decision)
    }
}
