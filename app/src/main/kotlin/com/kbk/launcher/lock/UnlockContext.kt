package com.kbk.launcher.lock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kbk.launcher.container

/** Settings, emergency unlocks left and other locked apps, for the unlock screen (C-06..C-08). */
@Composable
fun rememberUnlockContext(packageName: String): UnlockContext? {
    val c = LocalContext.current.container
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val context by produceState<UnlockContext?>(null, settings, packageName) {
        val s = settings ?: return@produceState
        value = UnlockContext(
            defaultMinutes = s.defaultUnlockMinutes,
            emergencyPerDay = s.emergencyUnlocksPerDay,
            emergencyLeft = c.locks.emergencyLeft(),
            otherLocked = (c.locks.lockedNow() - packageName).size,
        )
    }
    return context
}
