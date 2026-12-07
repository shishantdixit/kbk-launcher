package com.kbk.launcher.home

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kbk.launcher.data.LauncherLayout
import com.kbk.launcher.data.LockedException
import com.kbk.launcher.lock.BreathingStep
import com.kbk.launcher.lock.UnlockFlow
import com.kbk.launcher.lock.rememberUnlockContext
import com.kbk.launcher.rules.LauncherRules
import com.kbk.launcher.rules.LauncherStatus
import com.kbk.launcher.ui.LauncherColors
import com.kbk.launcher.ui.LauncherTheme
import com.kbk.launcher.ui.LauncherThemes
import kotlinx.coroutines.launch

sealed interface LauncherScreen {
    data object Home : LauncherScreen
    /** All apps; [search] opens it with the keyboard up. */
    data class Apps(val search: Boolean = false) : LauncherScreen
    data object Settings : LauncherScreen
    data object EndLock : LauncherScreen
    data class Unlock(val row: LauncherRow) : LauncherScreen
}

/**
 * KBK Launcher (L-01..L-16): a Home screen with the lock built in. Tapping a locked app goes straight to the
 * 30-second breathing, so it never opens first. Two styles: a calm list, or a grid with category folders.
 */
class LauncherActivity : ComponentActivity() {
    private val model: LauncherModel by viewModels { viewModelFactory { initializer { LauncherModel(this@LauncherActivity.application) } } }
    private val screen = mutableStateOf<LauncherScreen>(LauncherScreen.Home)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val palette = LauncherThemes.byId(state?.settings?.theme ?: LauncherThemes.forest.id)
            LaunchedEffect(palette.light) {
                val style = if (palette.light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            LauncherTheme(palette) {
                CompositionLocalProvider(LocalContentColor provides LauncherColors.text) {
                    val scope = rememberCoroutineScope()
                    val s = state
                    val dimOn = s?.settings?.dim != false
                    val grid = s?.settings?.layout == LauncherLayout.GRID
                    // Light themes need a stronger layer; the grid shows more of the wallpaper.
                    val dim = when {
                        palette.light -> if (dimOn) 0.93f else 0.72f
                        grid -> if (dimOn) 0.55f else 0.2f
                        else -> if (dimOn) 0.82f else 0.45f
                    }
                    Box(Modifier.fillMaxSize().background(LauncherColors.ground.copy(alpha = dim))) {
                        if (s == null) return@Box
                        val current = screen.value
                        // Back never closes Home (that would restart the launcher); elsewhere it returns to Home.
                        BackHandler { if (current != LauncherScreen.Home) screen.value = LauncherScreen.Home }
                        if (!s.settings.setupDone) {
                            SetupScreen(
                                model = model,
                                onLock = { apps -> scope.launch { guarded { model.setLocked(apps) } } },
                                onSetHome = { SystemActions.openHomeSettings(this@LauncherActivity) },
                                onDone = { model.update { it.copy(setupDone = true) } },
                            )
                            return@Box
                        }
                        val actions = RowActions(
                            open = { row -> scope.launch { open(model.fresh(row)) } },
                            info = { model.catalog.openAppInfo(it.app) },
                            uninstall = { model.catalog.uninstall(it.app) },
                            toggleFavourite = { row ->
                                model.setFavourites {
                                    if (row.app.packageName in it) LauncherRules.removeFavourite(it, row.app.packageName)
                                    else LauncherRules.addFavourite(it, row.app.packageName)
                                }
                            },
                            toggleHidden = { row ->
                                model.update {
                                    val hidden = it.hidden
                                    it.copy(hidden = if (row.app.packageName in hidden) hidden - row.app.packageName else hidden + row.app.packageName)
                                }
                            },
                            toggleLock = { row ->
                                val locked = s.settings.lockedPackages
                                val pkg = row.app.packageName
                                scope.launch { guarded { model.setLocked(if (pkg in locked) locked - pkg else locked + pkg) } }
                            },
                            moveTo = { row, category -> model.moveTo(row.app.packageName, category) },
                        )
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = {
                                if (targetState is LauncherScreen.Apps) {
                                    (slideInVertically(tween(220)) { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
                                } else {
                                    fadeIn(tween(180)) togetherWith (slideOutVertically(tween(180)) { it / 8 } + fadeOut(tween(160)))
                                }
                            },
                            label = "launcher",
                        ) { target ->
                            when (target) {
                                LauncherScreen.Home -> if (grid) {
                                    GridHome(
                                        state = s,
                                        actions = actions,
                                        onAllApps = { screen.value = LauncherScreen.Apps() },
                                        onSettings = { screen.value = LauncherScreen.Settings },
                                        onSearch = { screen.value = LauncherScreen.Apps(search = true) },
                                        onClock = { SystemActions.openClock(this@LauncherActivity) },
                                        onNotifications = { SystemActions.expandNotifications(this@LauncherActivity) },
                                    )
                                } else {
                                    LauncherHome(
                                        state = s,
                                        actions = actions,
                                        onAllApps = { screen.value = LauncherScreen.Apps() },
                                        onSettings = { screen.value = LauncherScreen.Settings },
                                        onOpenDetox = { screen.value = LauncherScreen.Settings },
                                        onClock = { SystemActions.openClock(this@LauncherActivity) },
                                        onCalendar = { SystemActions.openCalendar(this@LauncherActivity) },
                                        onNotifications = { SystemActions.expandNotifications(this@LauncherActivity) },
                                        onDoubleTap = {},
                                    )
                                }
                                is LauncherScreen.Apps -> if (grid) {
                                    GridDrawer(s, actions, focusSearch = target.search, onBack = { screen.value = LauncherScreen.Home }, onSettings = { screen.value = LauncherScreen.Settings })
                                } else {
                                    AllApps(s, actions, onBack = { screen.value = LauncherScreen.Home }, onSettings = { screen.value = LauncherScreen.Settings })
                                }
                                LauncherScreen.Settings -> SettingsScreen(
                                    state = s,
                                    isDefaultHome = SystemActions.isDefaultHome(this@LauncherActivity),
                                    hasUsageAccess = model.catalog.hasUsageAccess(),
                                    model = model,
                                    onBack = { screen.value = LauncherScreen.Home },
                                    onSetHome = { SystemActions.openHomeSettings(this@LauncherActivity) },
                                    onUsageAccess = { SystemActions.open(this@LauncherActivity, model.catalog.usageAccessIntent()) },
                                    onSetLocked = { apps -> scope.launch { guarded { model.setLocked(apps) } } },
                                    onEndLock = { screen.value = LauncherScreen.EndLock },
                                )
                                LauncherScreen.EndLock -> BreathingStep(
                                    title = "Relax first",
                                    packageName = null,
                                    cancelText = "Keep the lock",
                                    onDone = {
                                        scope.launch {
                                            model.endLock()
                                            Toast.makeText(this@LauncherActivity, "The lock is off", Toast.LENGTH_SHORT).show()
                                            screen.value = LauncherScreen.Settings
                                        }
                                    },
                                    onCancel = { screen.value = LauncherScreen.Settings },
                                )
                                is LauncherScreen.Unlock -> rememberUnlockContext(target.row.app.packageName)?.let { unlock ->
                                    UnlockFlow(
                                        packageName = target.row.app.packageName,
                                        label = target.row.app.label,
                                        unlock = unlock,
                                        startWithBreathing = true,
                                        onUnlock = { choice ->
                                            scope.launch {
                                                val ok = guarded { model.unlock(target.row.app.packageName, choice) }
                                                screen.value = LauncherScreen.Home
                                                if (ok) model.catalog.launch(target.row.app)
                                            }
                                        },
                                        onKeepLocked = { screen.value = LauncherScreen.Home },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Runs [block]; a refused action shows its message. Returns whether it worked. */
    private suspend fun guarded(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: LockedException) {
        Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        false
    }

    /** Tap on an app: locked → breathing; else open it (L-08). */
    private fun open(row: LauncherRow) {
        when (row.status) {
            LauncherStatus.Locked, is LauncherStatus.Blocked -> screen.value = LauncherScreen.Unlock(row)
            else -> {
                model.catalog.launch(row.app)
                screen.value = LauncherScreen.Home
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (Intent.ACTION_MAIN == intent.action && screen.value != LauncherScreen.EndLock) screen.value = LauncherScreen.Home
    }

    override fun onStart() {
        super.onStart()
        model.onVisible()
    }

    override fun onStop() {
        model.onHidden()
        // Leaving the breathing screen restarts it next time; leaving All apps returns to Home.
        if (screen.value !is LauncherScreen.Settings) screen.value = LauncherScreen.Home
        super.onStop()
    }
}
