package com.kbk.launcher.lock

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kbk.launcher.rules.Challenge
import com.kbk.launcher.rules.UnlockChoice
import com.kbk.launcher.ui.AppIcon
import kotlinx.coroutines.delay

/** "15 min", "1 hour", "1 day". */
fun formatUnlockOption(minutes: Int): String = when {
    minutes % (24 * 60) == 0 -> if (minutes == 24 * 60) "1 day" else "${minutes / (24 * 60)} days"
    minutes % 60 == 0 -> if (minutes == 60) "1 hour" else "${minutes / 60} hours"
    else -> "$minutes min"
}

private enum class Phase { LOCKED, BREATHING, CHOOSE }

/** What the unlock screen needs to know besides the app (C-06..C-08). */
data class UnlockContext(
    val defaultMinutes: Int,
    /** Emergency unlocks allowed a day; 0 hides the button. */
    val emergencyPerDay: Int,
    val emergencyLeft: Int,
    /** Other challenge apps locked right now, for "Unlock all". */
    val otherLocked: Int,
)

/**
 * The unlock flow for a challenge app (C-02..C-08): locked screen, then 30 seconds of breathing that start
 * again whenever the user leaves the screen, then how long and which apps to unlock. An emergency unlock skips
 * the breathing and uses one of the day's emergency unlocks.
 */
@Composable
fun UnlockFlow(
    packageName: String,
    label: String,
    unlock: UnlockContext,
    startWithBreathing: Boolean,
    onUnlock: (UnlockChoice) -> Unit,
    onKeepLocked: () -> Unit,
) {
    var phase by remember { mutableStateOf(if (startWithBreathing) Phase.BREATHING else Phase.LOCKED) }
    var emergency by remember { mutableStateOf(false) }
    val onEmergency = {
        emergency = true
        phase = Phase.CHOOSE
    }
    when (phase) {
        Phase.LOCKED -> CenteredColumn {
            Box(contentAlignment = Alignment.BottomEnd) {
                AppIcon(packageName, Modifier.size(72.dp))
                Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("$label is locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "KBK Launcher keeps $label locked. To open it, relax and breathe for ${Challenge.BREATH_SECONDS} seconds first.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
            Button(onClick = onKeepLocked, modifier = Modifier.fillMaxWidth()) { Text("Keep it locked") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { phase = Phase.BREATHING }, modifier = Modifier.fillMaxWidth()) { Text("Unlock $label") }
            EmergencyButton(unlock, onEmergency)
        }
        Phase.BREATHING -> BreathingStep(
            title = "Relax",
            packageName = packageName,
            cancelText = "Keep it locked",
            onDone = {
                emergency = false
                phase = Phase.CHOOSE
            },
            onCancel = onKeepLocked,
            extra = { EmergencyButton(unlock, onEmergency) },
        )
        Phase.CHOOSE -> ChooseLength(label, unlock, emergency, onUnlock, onKeepLocked)
    }
}

/** "Emergency unlock · 2 left today", or why it can't be used; nothing when emergency unlocks are off (C-06). */
@Composable
private fun EmergencyButton(unlock: UnlockContext, onClick: () -> Unit) {
    if (unlock.emergencyPerDay <= 0) return
    Spacer(Modifier.height(8.dp))
    if (unlock.emergencyLeft > 0) {
        TextButton(onClick = onClick) {
            Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Emergency unlock · ${unlock.emergencyLeft} left today")
        }
    } else {
        Text(
            "No emergency unlocks left today",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
        )
    }
}

/**
 * 30 seconds of breathing. The count runs only while the screen is visible and starts again from 30 each
 * time the user comes back to it.
 */
@Composable
fun BreathingStep(
    title: String,
    packageName: String?,
    cancelText: String,
    onDone: () -> Unit,
    onCancel: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var left by remember { mutableIntStateOf(Challenge.BREATH_SECONDS) }
    val done by rememberUpdatedState(onDone)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            left = Challenge.BREATH_SECONDS
            while (left > 0) {
                delay(1_000)
                left = Challenge.breathTick(left)
            }
            done()
        }
    }
    val breath = rememberInfiniteTransition(label = "breath")
    val scale by breath.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scale",
    )
    CenteredColumn {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("Breathe in as the circle grows, out as it shrinks.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(220.dp).scale(scale).background(MaterialTheme.colorScheme.primaryContainer, CircleShape))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (packageName != null) AppIcon(packageName, Modifier.size(40.dp))
                Text(
                    "$left",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("breath-seconds"),
                )
            }
        }
        Spacer(Modifier.height(32.dp))
        Text(
            "Stay on this screen. If you leave, the ${Challenge.BREATH_SECONDS} seconds start again.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onCancel) { Text(cancelText) }
        extra()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChooseLength(label: String, unlock: UnlockContext, emergency: Boolean, onUnlock: (UnlockChoice) -> Unit, onKeepLocked: () -> Unit) {
    val default = if (unlock.defaultMinutes in Challenge.UNLOCK_OPTIONS) unlock.defaultMinutes else Challenge.DEFAULT_UNLOCK_MINUTES
    var minutes by remember { mutableIntStateOf(default) }
    var all by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    CenteredColumn {
        Text(if (emergency) "Emergency unlock" else "Well done", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (emergency) "No breathing this time. This uses 1 of your ${unlock.emergencyLeft} emergency unlocks left today." else
                "How long should it stay unlocked? It locks again on its own.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Challenge.UNLOCK_OPTIONS.forEach { option ->
                FilterChip(selected = minutes == option, onClick = { minutes = option }, label = { Text(formatUnlockOption(option)) })
            }
        }
        if (unlock.otherLocked > 0) {
            Spacer(Modifier.height(16.dp))
            Text("Unlock", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                FilterChip(selected = !all, onClick = { all = false }, label = { Text("Only $label") })
                FilterChip(selected = all, onClick = { all = true }, label = { Text("All locked apps (${unlock.otherLocked + 1})") })
            }
        }
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                if (!sent) {
                    sent = true
                    onUnlock(UnlockChoice(minutes, all, emergency))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Unlock ${if (all) "all" else label} for ${formatUnlockOption(minutes)}") }
        TextButton(onClick = onKeepLocked) { Text("Keep ${if (all) "them" else "it"} locked") }
    }
}

@Composable
private fun CenteredColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}
