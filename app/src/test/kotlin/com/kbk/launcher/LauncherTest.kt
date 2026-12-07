package com.kbk.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kbk.launcher.data.LauncherLayout
import com.kbk.launcher.data.UnlockEntity
import com.kbk.launcher.home.LauncherActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** KBK Launcher end to end on Robolectric, with screenshots for docs/screenshots (L-01..L-16). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class LauncherTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val c get() = TestSetup.context.container
    private val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
    private val insta = "com.instagram.android"
    private val youtube = "com.google.android.youtube"
    private val facebook = "com.facebook.katana"

    @Before fun seed() {
        TestSetup.installApps()
        val now = System.currentTimeMillis()
        runBlocking {
            c.settings.update {
                it.copy(
                    setupDone = true,
                    layout = LauncherLayout.GRID,
                    lockedPackages = setOf(insta, youtube, facebook),
                    lockStartedAtMs = now - 2 * 86_400_000L,
                    favourites = listOf("com.whatsapp", "com.android.chrome", "com.android.camera", "com.google.android.apps.maps", youtube),
                )
            }
            c.dao.insertUnlock(UnlockEntity(packageName = youtube, atMs = now, untilMs = now + 12 * 60_000, minutes = 15))
        }
    }

    @After fun reset() {
        runBlocking {
            c.settings.update { com.kbk.launcher.data.Settings() }
            c.dao.endAllUnlocks(System.currentTimeMillis())
        }
    }

    private fun save(scenario: ActivityScenario<LauncherActivity>, name: String) {
        compose.waitForIdle()
        scenario.onActivity {
            val view = it.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF35506B.toInt()) // stands in for the wallpaper
            view.draw(canvas)
            File(dir, "$name.png").outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForDescription(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun gridHomeShowsFoldersDockAndLocks() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Money folder")
            waitForDescription("Social folder")
            compose.onNodeWithTag("launcher-dock").assertExists()
            save(scenario, "01-grid-home")
        }
    }

    @Test fun searchBarOpensSearchWithTheKeyboardAndAllAppsButtonOpensTheList() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            compose.onNodeWithTag("home-search").performClick()
            waitFor("FOLDERS")
            compose.waitForIdle()
            compose.onNodeWithTag("launcher-search").assertIsFocused()
            compose.onNodeWithTag("launcher-search").performTextInput("whats")
            waitForDescription("WhatsApp")
        }
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            save(scenario, "01-grid-home")
            compose.onNodeWithContentDescription("All apps").performClick()
            waitFor("ALL APPS")
        }
    }

    @Test fun openingAFolderShowsItsApps() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            compose.onNodeWithContentDescription("Social folder", substring = true).performClick()
            compose.onNodeWithTag("launcher-folder").assertExists()
            waitForDescription("Instagram, locked")
            save(scenario, "02-grid-folder")
        }
    }

    @Test fun tappingALockedAppStartsTheBreathingAndNeverOpensIt() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            compose.onNodeWithContentDescription("Social folder", substring = true).performClick()
            waitForDescription("Instagram, locked")
            compose.onNodeWithContentDescription("Instagram, locked").performClick()
            waitFor("Relax")
            scenario.onActivity { assertNull(shadowOf(it.application).nextStartedActivity) }
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(6_200)
            save(scenario, "05-locked-tap")
        }
    }

    @Test fun tappingAnOpenAppLaunchesIt() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("WhatsApp")
            compose.onNodeWithContentDescription("WhatsApp").performClick()
            var started: String? = null
            val end = System.currentTimeMillis() + 3_000
            while (started == null && System.currentTimeMillis() < end) {
                compose.waitForIdle()
                scenario.onActivity { started = shadowOf(it.application).nextStartedActivity?.component?.packageName }
                if (started == null) Thread.sleep(50)
            }
            assertEquals("com.whatsapp", started)
        }
    }

    @Test fun gridDrawerWithFoldersAndSearch() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            compose.onNodeWithTag("launcher-home").performTouchInput { swipeUp() }
            waitFor("FOLDERS")
            save(scenario, "03-grid-drawer")
            compose.onNodeWithTag("launcher-search").performTextInput("pay")
            waitForDescription("Google Pay")
            save(scenario, "04-grid-search")
        }
    }

    @Test fun listStyle() {
        runBlocking { c.settings.update { it.copy(layout = LauncherLayout.LIST) } }
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitFor("WhatsApp")
            waitFor("12m left")
            save(scenario, "06-list-home")
        }
    }

    @Test fun settingsWithStylesAndLock() {
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitForDescription("Social folder")
            compose.onNodeWithTag("launcher-home").performTouchInput { swipeUp() }
            waitFor("FOLDERS")
            compose.onNodeWithContentDescription("Launcher settings").performClick()
            waitForDescription("Grid style, selected")
            save(scenario, "07-settings")
            compose.onNodeWithContentDescription("List style").performScrollTo().performClick()
            var list = false
            val end = System.currentTimeMillis() + 8_000
            while (!list && System.currentTimeMillis() < end) {
                compose.waitForIdle()
                list = compose.onAllNodes(hasContentDescription("List style, selected")).fetchSemanticsNodes().isNotEmpty()
                if (!list) Thread.sleep(100)
            }
            assertEquals(true, list)
        }
    }

    @Test fun firstRunSetup() {
        runBlocking { c.settings.update { com.kbk.launcher.data.Settings() } }
        ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
            waitFor("Pick a style")
            save(scenario, "00-setup")
        }
    }
}
