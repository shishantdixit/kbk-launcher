package com.kbk.launcher.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kbk.launcher.container
import com.kbk.launcher.data.LauncherLayout
import com.kbk.launcher.rules.Challenge
import com.kbk.launcher.ui.AppIcon
import com.kbk.launcher.ui.AppPickerDialog
import com.kbk.launcher.ui.LauncherColors

/** First run (L-01, L-16, C-01): pick a style, choose apps to lock, set as Home. */
@Composable
fun SetupScreen(model: LauncherModel, onLock: (Set<String>) -> Unit, onSetHome: () -> Unit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var layout by rememberSaveable { mutableStateOf(LauncherLayout.GRID) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LinearProgressIndicator(progress = { (step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
        when (step) {
            0 -> {
                Heading("KBK Launcher")
                Body("A calm Home screen. Apps that eat your time stay locked until you breathe for ${Challenge.BREATH_SECONDS} seconds.")
                Body("Pick a style. You can change it any time in launcher settings.")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StyleCard("Grid", "Icons, folders by category, a dock", LauncherLayout.GRID, layout == LauncherLayout.GRID, Modifier.weight(1f)) { layout = LauncherLayout.GRID }
                    StyleCard("List", "Calm, names only", LauncherLayout.LIST, layout == LauncherLayout.LIST, Modifier.weight(1f)) { layout = LauncherLayout.LIST }
                }
                Button(onClick = {
                    model.update { it.copy(layout = layout) }
                    step = 1
                }, modifier = Modifier.fillMaxWidth()) { Text("Next") }
            }
            1 -> LockStep(onNext = { apps ->
                if (apps.isNotEmpty()) onLock(apps)
                step = 2
            })
            else -> {
                Heading("Make it your Home screen")
                Body("In the list that opens, choose KBK Launcher as the Home app. You can switch back to your old Home screen there at any time.")
                Button(onClick = onSetHome, modifier = Modifier.fillMaxWidth()) { Text("Choose Home app") }
                TextButton(onClick = onDone) { Text("Done") }
            }
        }
    }
}

@Composable
private fun LockStep(onNext: (Set<String>) -> Unit) {
    val c = LocalContext.current.container
    var selected by remember { mutableStateOf(Challenge.DEFAULT_APPS.keys.toSet()) }
    var extra by remember { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableStateOf(false) }
    Heading("Apps to lock")
    Body("These stay locked until you breathe for ${Challenge.BREATH_SECONDS} seconds. Then you choose 15 minutes, 1 hour or 1 day.")
    (Challenge.DEFAULT_APPS.keys + extra).forEach { pkg ->
        val checked = pkg in selected
        Row(
            Modifier.fillMaxWidth().clickable { selected = if (checked) selected - pkg else selected + pkg }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(pkg, Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.catalog.label(pkg), color = LauncherColors.text, fontSize = 17.sp)
                if (!c.catalog.isInstalled(pkg)) Text("Not installed: locks once you install it", color = LauncherColors.quiet, fontSize = 12.sp)
            }
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
    TextButton(onClick = { picking = true }) { Text("Add more apps") }
    Button(onClick = { onNext(selected) }, modifier = Modifier.fillMaxWidth()) { Text(if (selected.isEmpty()) "Skip" else "Lock ${selected.size} apps") }
    if (picking) {
        AppPickerDialog("Apps to lock", selected, onDismiss = { picking = false }) {
            picking = false
            selected = it
            extra = it - Challenge.DEFAULT_APPS.keys
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = LauncherColors.text)

@Composable
private fun Body(text: String) = Text(text, fontSize = 16.sp, color = LauncherColors.quiet)

