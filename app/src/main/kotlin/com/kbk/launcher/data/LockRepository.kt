package com.kbk.launcher.data

import com.kbk.launcher.rules.BlockState
import com.kbk.launcher.rules.Challenge
import com.kbk.launcher.rules.ExtensionSettings
import com.kbk.launcher.rules.PauseSettings
import com.kbk.launcher.rules.UnlockChoice
import com.kbk.launcher.rules.startMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime

/** Thrown for things the rules do not allow; the message is shown as is. */
class LockedException(message: String) : Exception(message)

/** Locked apps, unlocking after the breathing or with an emergency unlock, ending the lock (C-01..C-08). */
class LockRepository(
    private val dao: LockDao,
    private val settings: SettingsStore,
    private val catalog: AppCatalog,
    private val clock: Clock,
) {
    /** The lock rules' view of right now (only the challenge lock applies in the launcher). */
    suspend fun state(now: ZonedDateTime = ZonedDateTime.now(clock)): BlockState = withContext(Dispatchers.IO) {
        BlockState(
            limits = emptyList(),
            schedules = emptyList(),
            focus = null,
            pause = PauseSettings(emptySet()),
            extensions = ExtensionSettings(),
            extensionMinutesToday = emptyMap(),
            extensionsTodayTotal = 0,
            lastOpenedAnywayMs = emptyMap(),
            guardPackages = emptySet(),
            challenge = settings.current().lockedPackages,
            unlockedUntilMs = unlockedUntil(now.toInstant().toEpochMilli()),
        )
    }

    suspend fun unlockedUntil(nowMs: Long = clock.millis()): Map<String, Long> =
        dao.activeUnlocks(nowMs).associate { it.packageName to it.atMs }

    /** Replaces the locked apps; a locked installed app can be dropped only after it was unlocked (C-05). */
    suspend fun setLocked(packages: Set<String>) {
        val current = settings.current().lockedPackages
        val unlocked = unlockedUntil()
        val now = clock.millis()
        val blocked = (current - packages).filterNot { Challenge.canRemove(it, catalog.isInstalled(it), unlocked, now) }
        if (blocked.isNotEmpty()) {
            throw LockedException("Unlock ${blocked.joinToString { catalog.label(it) }} first to take it off the lock.")
        }
        settings.update {
            it.copy(lockedPackages = packages, lockStartedAtMs = if (it.lockRunning && packages.isNotEmpty()) it.lockStartedAtMs else if (packages.isEmpty()) 0 else now)
        }
    }

    /**
     * Unlocks [packageName], or every locked app with [UnlockChoice.all] (C-08). An emergency unlock (C-06) needs one
     * left today and counts once however many apps it opens. Returns the apps opened.
     */
    suspend fun unlock(packageName: String, choice: UnlockChoice): Set<String> {
        val now = clock.millis()
        if (choice.emergency && emergencyLeft() <= 0) throw LockedException("No emergency unlocks left today. Breathe for 30 seconds to unlock.")
        val targets = Challenge.unlockTargets(packageName, choice.all, settings.current().lockedPackages, unlockedUntil(now), now)
        val until = Challenge.unlockUntil(now, choice.minutes)
        targets.forEach { dao.insertUnlock(UnlockEntity(packageName = it, atMs = now, untilMs = until, minutes = choice.minutes, emergency = choice.emergency)) }
        return targets
    }

    /** Turns the lock off; the screen asks for the 30 seconds of breathing first (C-05). */
    suspend fun endLock() {
        settings.update { it.copy(lockedPackages = emptySet(), lockStartedAtMs = 0) }
        dao.endAllUnlocks(clock.millis())
    }

    suspend fun lockNow(packageName: String) = dao.endUnlocks(packageName, clock.millis())

    private fun startOfToday(): Long = LocalDate.now(clock).startMs(clock.zone)

    suspend fun emergencyLeft(): Int =
        Challenge.emergencyLeft(dao.emergencyUsedSince(startOfToday()), settings.current().emergencyUnlocksPerDay)

    suspend fun unlocksToday(): Int = dao.unlocksSince(startOfToday())

    suspend fun lockedNow(): Set<String> {
        val locked = settings.current().lockedPackages
        val unlocked = unlockedUntil()
        val now = clock.millis()
        return locked.filter { Challenge.isLocked(it, locked, unlocked, now) }.toSet()
    }
}
