package com.kbk.launcher

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kbk.launcher.data.LockDatabase
import com.kbk.launcher.data.LockRepository
import com.kbk.launcher.data.LockedException
import com.kbk.launcher.data.Settings
import com.kbk.launcher.rules.UnlockChoice
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock

@RunWith(AndroidJUnit4::class)
class LockRepositoryTest {
    private lateinit var db: LockDatabase
    private val c get() = TestSetup.context.container
    private val insta = "com.instagram.android"
    private val youtube = "com.google.android.youtube"
    private val notInstalled = "com.example.gone"

    @Before fun setUp() {
        TestSetup.installApps()
        db = Room.inMemoryDatabaseBuilder(TestSetup.context, LockDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() {
        runBlocking { c.settings.update { Settings() } }
        db.close()
    }

    private fun repo() = LockRepository(db.dao(), c.settings, c.catalog, Clock.systemDefaultZone())

    @Test fun `locked installed apps come off the lock only after an unlock`() = runBlocking {
        val r = repo()
        r.setLocked(setOf(insta, youtube, notInstalled))
        assertTrue(c.settings.current().lockStartedAtMs > 0)
        assertThrows(LockedException::class.java) { runBlocking { r.setLocked(setOf(youtube)) } }
        r.setLocked(setOf(insta, youtube)) // not installed, so it can go
        r.unlock(insta, UnlockChoice(15, all = false, emergency = false))
        r.setLocked(setOf(youtube))
        assertEquals(setOf(youtube), c.settings.current().lockedPackages)
    }

    @Test fun `emergency unlocks count once per unlock and stop at the daily number`() = runBlocking {
        val r = repo()
        c.settings.update { it.copy(emergencyUnlocksPerDay = 1) }
        r.setLocked(setOf(insta, youtube))
        assertEquals(setOf(insta, youtube), r.unlock(insta, UnlockChoice(15, all = true, emergency = true)))
        assertEquals(0, r.emergencyLeft())
        r.lockNow(insta)
        assertThrows(LockedException::class.java) { runBlocking { r.unlock(insta, UnlockChoice(15, false, emergency = true)) } }
        r.unlock(insta, UnlockChoice(15, false, emergency = false))
        assertEquals(setOf(insta, youtube), r.unlockedUntil().keys)
    }

    @Test fun `ending the lock clears apps and unlocks`() = runBlocking {
        val r = repo()
        r.setLocked(setOf(insta))
        r.unlock(insta, UnlockChoice(60, false, false))
        r.endLock()
        assertTrue(r.unlockedUntil().isEmpty())
        assertTrue(c.settings.current().lockedPackages.isEmpty())
    }
}
