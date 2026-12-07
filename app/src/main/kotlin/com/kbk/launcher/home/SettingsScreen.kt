package com.kbk.launcher.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kbk.launcher.data.LauncherLayout
import com.kbk.launcher.lock.formatUnlockOption
import com.kbk.launcher.rules.Challenge
import com.kbk.launcher.rules.LauncherRules
import com.kbk.launcher.ui.AppIcon
import com.kbk.launcher.ui.AppPickerDialog
import com.kbk.launcher.ui.LauncherColors
import com.kbk.launcher.ui.LauncherPalette
import com.kbk.launcher.ui.LauncherThemes

/** Launcher settings (L-14..L-16, C-01, C-06, C-07). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: LauncherState,
    isDefaultHome: Boolean,
    hasUsageAccess: Boolean,
    model: LauncherModel,
    onBack: () -> Unit,
    onSetHome: () -> Unit,
    onUsageAccess: () -> Unit,
    onSetLocked: (Set<String>) -> Unit,
    onEndLock: () -> Unit,
) {
    val s = state.settings
    var picking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LauncherColors.text) }
            Text("Launcher settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = LauncherColors.text)
        }
        if (!isDefaultHome) {
            Row(
                Modifier.fillMaxWidth().background(LauncherColors.accent, RoundedCornerShape(18.dp)).clickable(onClick = onSetHome)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Set KBK Launcher as Home", color = LauncherColors.onAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = LauncherColors.onAccent)
            }
        }
        Card {
            Title("Style")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StyleCard("List", "Calm, names only", LauncherLayout.LIST, s.layout == LauncherLayout.LIST, Modifier.weight(1f)) { model.update { it.copy(layout = LauncherLayout.LIST) } }
                StyleCard("Grid", "Icons and folders", LauncherLayout.GRID, s.layout == LauncherLayout.GRID, Modifier.weight(1f)) { model.update { it.copy(layout = LauncherLayout.GRID) } }
            }
            if (s.layout == LauncherLayout.GRID) {
                Note("Apps are sorted into folders like Chat, Social, Videos and Money. Long-press an app and choose Move to folder to change it.")
                if (s.categoryOverrides.isNotEmpty()) {
                    TextButton(onClick = { model.update { it.copy(categoryOverrides = emptySet()) } }) { Text("Undo my folder changes (${s.categoryOverrides.size})") }
                }
            }
        }
        Card {
            Title("Colours")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LauncherThemes.all.forEach { palette ->
                    ThemeSwatch(palette, selected = palette.id == LauncherThemes.byId(s.theme).id) { model.update { it.copy(theme = palette.id) } }
                }
            }
        }
        Card {
            Title("Lock")
            if (s.lockRunning) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { s.lockedPackages.take(8).forEach { AppIcon(it, Modifier.size(30.dp)) } }
                Note("${s.lockedPackages.size} apps locked. To open one, breathe for ${Challenge.BREATH_SECONDS} seconds.")
            } else {
                Note("No apps locked. Locked apps open only after ${Challenge.BREATH_SECONDS} seconds of breathing.")
            }
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Text(if (s.lockRunning) "Change locked apps" else "Choose apps to lock") }
            Text("Unlock for, by default", color = LauncherColors.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Challenge.UNLOCK_OPTIONS.forEach { m -> Chip(formatUnlockOption(m), s.defaultUnlockMinutes == m) { model.update { it.copy(defaultUnlockMinutes = m) } } }
            }
            Text("Emergency unlocks a day", color = LauncherColors.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Challenge.EMERGENCY_OPTIONS.forEach { n -> Chip(if (n == 0) "Off" else "$n", s.emergencyUnlocksPerDay == n) { model.update { it.copy(emergencyUnlocksPerDay = n) } } }
            }
            Note("An emergency unlock skips the breathing. ${state.emergencyLeft} left today.")
            if (s.lockRunning) TextButton(onClick = onEndLock) { Text("Turn off the lock", color = Color(0xFFE5866F)) }
        }
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(if (s.layout == LauncherLayout.GRID) "Dock (first 5) and favourites" else "Favourites on Home", Modifier.weight(1f))
                Text("${state.favourites.size} of ${LauncherRules.MAX_FAVOURITES}", color = LauncherColors.quiet, fontSize = 13.sp)
            }
            state.favourites.forEachIndexed { i, row ->
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.app.label, color = LauncherColors.text, modifier = Modifier.weight(1f))
                    IconButton(onClick = { model.setFavourites { LauncherRules.moveFavourite(it, row.app.packageName, -1) } }, enabled = i > 0) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Move ${row.app.label} up")
                    }
                    IconButton(onClick = { model.setFavourites { LauncherRules.moveFavourite(it, row.app.packageName, 1) } }, enabled = i < state.favourites.size - 1) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Move ${row.app.label} down")
                    }
                    IconButton(onClick = { model.setFavourites { LauncherRules.removeFavourite(it, row.app.packageName) } }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove ${row.app.label}")
                    }
                }
            }
            Note("Add apps: long-press any app and choose Add to Home.")
        }
        Card {
            Title("Look")
            if (s.layout == LauncherLayout.LIST) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Text size", color = LauncherColors.text, modifier = Modifier.weight(1f))
                    listOf("S", "M", "L").forEachIndexed { i, label -> Chip(label, s.textSize == i, Modifier.padding(start = 6.dp)) { model.update { it.copy(textSize = i) } } }
                }
                Toggle("Small app icons", "Off keeps the list to names only", s.icons) { v -> model.update { it.copy(icons = v) } }
                if (s.icons) Toggle("Grey icons", "Colourless icons pull less", s.greyscale) { v -> model.update { it.copy(greyscale = v) } }
            }
            Toggle("Today's time next to apps", "Only real numbers from usage access", s.showUsage && hasUsageAccess) { v ->
                if (v && !hasUsageAccess) onUsageAccess() else model.update { it.copy(showUsage = v) }
            }
            Toggle("Dim wallpaper", "Calmer, easier to read", s.dim) { v -> model.update { it.copy(dim = v) } }
        }
        Card {
            Title("Hidden apps")
            if (state.hiddenRows.isEmpty()) Note("None. Hide an app by long-pressing it.")
            state.hiddenRows.filter { !it.app.work }.distinctBy { it.app.packageName }.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.app.label, color = LauncherColors.text, modifier = Modifier.weight(1f))
                    TextButton(onClick = { model.update { it.copy(hidden = it.hidden - row.app.packageName) } }) { Text("Show") }
                }
            }
        }
        Note("KBK Launcher has no internet access. Everything stays on this phone.")
        Spacer(Modifier.height(12.dp))
    }
    if (picking) {
        AppPickerDialog("Apps to lock", s.lockedPackages, onDismiss = { picking = false }) {
            picking = false
            onSetLocked(it)
        }
    }
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = Text(text, fontWeight = FontWeight.Bold, color = LauncherColors.text, modifier = modifier)

@Composable
private fun Note(text: String) = Text(text, color = LauncherColors.quiet, fontSize = 13.sp)

@Composable
private fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LauncherColors.accent, selectedLabelColor = LauncherColors.onAccent),
        modifier = modifier,
    )
}

/** A small drawing of the List or Grid style (L-16). */
@Composable
internal fun StyleCard(name: String, detail: String, layout: LauncherLayout, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip14()
            .border(if (selected) 2.5.dp else 1.dp, if (selected) LauncherColors.accent else LauncherColors.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .semantics { contentDescription = "$name style" + if (selected) ", selected" else "" },
    ) {
        Box(Modifier.fillMaxWidth().height(92.dp).background(LauncherColors.ground, RoundedCornerShape(10.dp)).padding(10.dp)) {
            if (layout == LauncherLayout.LIST) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.align(Alignment.BottomStart)) {
                    listOf(46, 60, 38, 52).forEach { w -> Box(Modifier.size(width = w.dp, height = 7.dp).background(LauncherColors.text, RoundedCornerShape(4.dp))) }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(4) { i -> Box(Modifier.size(16.dp).background(if (i == 0) LauncherColors.accent else LauncherColors.quiet, RoundedCornerShape(5.dp))) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(18.dp).background(LauncherColors.surface, RoundedCornerShape(9.dp)))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = LauncherColors.text)
        Text(detail, fontSize = 12.sp, color = LauncherColors.quiet)
    }
}

private fun Modifier.clip14(): Modifier = this.then(Modifier.background(Color.Transparent, RoundedCornerShape(16.dp)))

/** A small preview of a colour theme: its ground, a text line and the accent dot (L-15). */
@Composable
private fun ThemeSwatch(palette: LauncherPalette, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick).semantics { contentDescription = "${palette.name} theme" + if (selected) ", selected" else "" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(width = 52.dp, height = 72.dp)
                .background(palette.ground, RoundedCornerShape(14.dp))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) LauncherColors.accent else LauncherColors.line, RoundedCornerShape(14.dp))
                .padding(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(width = 26.dp, height = 5.dp).background(palette.text, RoundedCornerShape(3.dp)))
                Box(Modifier.size(width = 18.dp, height = 5.dp).background(palette.quiet, RoundedCornerShape(3.dp)))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.size(10.dp).background(palette.accent, CircleShape))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(palette.name, fontSize = 12.sp, color = if (selected) LauncherColors.text else LauncherColors.quiet, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(LauncherColors.surface, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = LauncherColors.text)
            Text(detail, color = LauncherColors.quiet, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
