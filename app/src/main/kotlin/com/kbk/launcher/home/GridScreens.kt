package com.kbk.launcher.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kbk.launcher.rules.AppCategories
import com.kbk.launcher.rules.AppCategory
import com.kbk.launcher.rules.LauncherRules
import com.kbk.launcher.rules.LauncherStatus
import com.kbk.launcher.ui.AppIcon
import com.kbk.launcher.ui.LauncherColors
import com.kbk.launcher.ui.LocalLauncherPalette
import com.kbk.launcher.ui.formatDuration

private const val DOCK_SIZE = 5
private const val COLUMNS = 4

/** A folder or a single app on the grid (L-16). */
private sealed interface Tile {
    data class Folder(val category: AppCategory, val rows: List<LauncherRow>) : Tile
    data class App(val row: LauncherRow) : Tile
}

/** Folders with two or more apps stay folders; a folder of one is just the app. */
private fun tiles(rows: List<LauncherRow>): List<Tile> =
    AppCategories.folders(rows, { it.category }, { it.app.label }).map { (c, apps) ->
        if (apps.size == 1) Tile.App(apps.first()) else Tile.Folder(c, apps)
    }

/** Labels over the wallpaper get a soft shadow so they stay readable on any picture. */
@Composable
private fun labelStyle(): TextStyle {
    val light = LocalLauncherPalette.current.light
    return TextStyle(
        fontSize = 12.sp,
        color = LauncherColors.text,
        shadow = if (light) null else Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f),
    )
}

// ---------- Grid Home: clock, folders, dock (L-16) ----------

@Composable
fun GridHome(
    state: LauncherState,
    actions: RowActions,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onClock: () -> Unit,
    onNotifications: () -> Unit,
) {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var openFolder by remember { mutableStateOf<Tile.Folder?>(null) }
    val dock = state.favourites.take(DOCK_SIZE)
    val dockKeys = dock.map { it.app.key }.toSet()
    val grid = remember(state.rows, dockKeys) { tiles(state.rows.filter { it.app.key !in dockKeys }) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (drag < -threshold) onAllApps() else if (drag > threshold) onNotifications()
                            drag = 0f
                        },
                    ) { _, amount -> drag += amount }
                }
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onSettings() }) }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("launcher-home"),
        ) {
            ClockWidget(state, onClock)
            Spacer(Modifier.height(20.dp))
            // One tile per folder fits on one screen, so Home never scrolls: a swipe up always opens All apps.
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = false,
            ) {
                items(
                    grid,
                    key = { if (it is Tile.Folder) "f" + it.category.name else "a" + (it as Tile.App).row.app.key },
                    contentType = { if (it is Tile.Folder) 0 else 1 },
                ) { tile ->
                    when (tile) {
                        is Tile.Folder -> FolderTile(tile) { openFolder = tile }
                        is Tile.App -> AppTile(tile.row, state, actions)
                    }
                }
            }
            SearchRow(onSearch, onAllApps)
            Dock(dock, state, actions)
        }
        FolderPanel(openFolder, state, actions) { openFolder = null }
    }
}

/** A search bar and an All apps button above the dock: one tap, no swipe needed (L-07, L-17). */
@Composable
private fun SearchRow(onSearch: () -> Unit, onAllApps: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(LauncherColors.surface.copy(alpha = 0.72f))
                .clickable(onClick = onSearch)
                .padding(horizontal = 16.dp)
                .testTag("home-search"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = LauncherColors.quiet)
            Spacer(Modifier.width(10.dp))
            Text("Search apps", color = LauncherColors.quiet, fontSize = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(LauncherColors.surface.copy(alpha = 0.72f))
                .clickable(onClick = onAllApps)
                .semantics { contentDescription = "All apps" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Apps, contentDescription = null, tint = LauncherColors.text) }
    }
}

@Composable
private fun ClockWidget(state: LauncherState, onClock: () -> Unit) {
    val now = rememberNow()
    val light = LocalLauncherPalette.current.light
    val shadow = if (light) null else Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 8f)
    Column(Modifier.padding(horizontal = 8.dp).clickable(onClick = onClock)) {
        Text(now.time, style = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Light, color = LauncherColors.text, shadow = shadow))
        Text(now.date, style = TextStyle(fontSize = 16.sp, color = LauncherColors.text, shadow = shadow))
        val parts = listOfNotNull(
            state.todayMs?.let { "${formatDuration(it)} today" },
            state.lockDay?.let { "Day $it" },
            if (state.settings.lockRunning) "${state.settings.lockedPackages.size} locked" else null,
        )
        if (parts.isNotEmpty()) {
            Text(parts.joinToString(" · "), style = TextStyle(fontSize = 13.sp, color = LauncherColors.quiet, shadow = shadow), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Dock(dock: List<LauncherRow>, state: LauncherState, actions: RowActions) {
    if (dock.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(LauncherColors.surface.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("launcher-dock"),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        dock.forEach { row -> AppTile(row, state, actions, showLabel = false, isFavourite = true) }
    }
}

// ---------- Tiles ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(row: LauncherRow, state: LauncherState, actions: RowActions, showLabel: Boolean = true, isFavourite: Boolean = row in state.favourites) {
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val locked = row.status is LauncherStatus.Locked || row.status is LauncherStatus.Blocked
    Box {
        Column(
            Modifier
                .width(76.dp)
                .combinedClickable(
                    onClick = { actions.open(row) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                )
                .semantics { contentDescription = row.app.label + if (locked) ", locked" else "" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                AppIcon(row.app.packageName, Modifier.size(54.dp), greyscale = locked, alpha = if (locked) 0.55f else 1f)
                StatusBadge(row.status)
            }
            if (showLabel) {
                Spacer(Modifier.height(6.dp))
                Text(row.app.label, style = labelStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        AppMenu(row, state, actions, isFavourite, expanded = menu, onDismiss = { menu = false })
    }
}

@Composable
private fun StatusBadge(status: LauncherStatus) {
    when (status) {
        LauncherStatus.Locked, is LauncherStatus.Blocked -> Box(
            Modifier.size(20.dp).background(LauncherColors.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Lock, contentDescription = null, tint = LauncherColors.text, modifier = Modifier.size(12.dp)) }
        is LauncherStatus.Unlocked -> Box(
            Modifier.size(20.dp).background(LauncherColors.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = LauncherColors.onAccent, modifier = Modifier.size(12.dp)) }
        LauncherStatus.Open -> Unit
    }
}

/** A rounded square showing the first four apps, with the folder name and app count (L-16). */
@Composable
private fun FolderTile(folder: Tile.Folder, onOpen: () -> Unit) {
    Column(
        Modifier.width(76.dp).clickable(onClick = onOpen).semantics { contentDescription = "${folder.category.title} folder, ${folder.rows.size} apps" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(LauncherColors.surface.copy(alpha = 0.78f)).padding(5.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                folder.rows.take(4).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pair.forEach { row ->
                            val locked = row.status is LauncherStatus.Locked || row.status is LauncherStatus.Blocked
                            AppIcon(row.app.packageName, Modifier.size(20.dp), greyscale = locked, alpha = if (locked) 0.55f else 1f)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(folder.category.title, style = labelStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** An open folder: a card over a dim layer; tap outside or Back closes it. */
@Composable
private fun FolderPanel(folder: Tile.Folder?, state: LauncherState, actions: RowActions, onClose: () -> Unit) {
    BackHandler(enabled = folder != null, onBack = onClose)
    AnimatedVisibility(folder != null, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            val f = folder ?: return@Box
            androidx.compose.animation.AnimatedVisibility(true, enter = scaleIn(initialScale = 0.9f), exit = scaleOut()) {
                Column(
                    Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(LauncherColors.surface.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                        .padding(20.dp)
                        .testTag("launcher-folder"),
                ) {
                    Text(f.category.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = LauncherColors.text)
                    Text("${f.rows.size} apps", fontSize = 13.sp, color = LauncherColors.quiet)
                    Spacer(Modifier.height(16.dp))
                    f.rows.chunked(COLUMNS).forEach { line ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            line.forEach { AppTile(it, state, actions) }
                            repeat(COLUMNS - line.size) { Spacer(Modifier.width(76.dp)) }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Grid drawer: search, folders, A–Z (L-05, L-07, L-16) ----------

@Composable
fun GridDrawer(state: LauncherState, actions: RowActions, focusSearch: Boolean, onBack: () -> Unit, onSettings: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            focus.requestFocus()
            keyboard?.show()
        }
    }
    var openFolder by remember { mutableStateOf<Tile.Folder?>(null) }
    val folders = remember(state.rows) { tiles(state.rows).filterIsInstance<Tile.Folder>() }
    val results = remember(query, state.rows) { LauncherRules.search(state.rows, query) { it.app.label } }
    val all = remember(state.rows) { LauncherRules.sorted(state.rows) { it.app.label } }
    val pullToClose = rememberPullToClose(onBack)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().testTag("launcher-all-apps")) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { results.firstOrNull()?.let { actions.open(it) } }),
                    shape = RoundedCornerShape(26.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = LauncherColors.surface,
                        unfocusedContainerColor = LauncherColors.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = LauncherColors.text,
                        unfocusedTextColor = LauncherColors.text,
                        cursorColor = LauncherColors.accent,
                        focusedPlaceholderColor = LauncherColors.quiet,
                        unfocusedPlaceholderColor = LauncherColors.quiet,
                        focusedLeadingIconColor = LauncherColors.quiet,
                        unfocusedLeadingIconColor = LauncherColors.quiet,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focus).testTag("launcher-search"),
                )
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Launcher settings", tint = LauncherColors.quiet) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(pullToClose).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (query.isNotBlank()) {
                    if (results.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Text("No app matches \"$query\"", color = LauncherColors.quiet, modifier = Modifier.padding(top = 16.dp)) }
                    }
                    items(results, key = { "r" + it.app.key }, contentType = { 1 }) { AppTile(it, state, actions) }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("Folders") }
                    items(folders, key = { "f" + it.category.name }, contentType = { 0 }) { folder -> FolderTile(folder) { openFolder = folder } }
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("All apps") }
                    items(all, key = { "a" + it.app.key }, contentType = { 1 }) { AppTile(it, state, actions) }
                }
            }
        }
        FolderPanel(openFolder, state, actions) { openFolder = null }
    }
    BackHandler(enabled = openFolder == null && query.isNotEmpty()) { query = "" }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = LauncherColors.quiet,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
    )
}

/** Pulling the list down past its top closes the drawer; flings and leftover scroll never count. */
@Composable
fun rememberPullToClose(onClose: () -> Unit): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    val close by rememberUpdatedState(onClose)
    return remember {
        object : NestedScrollConnection {
            var pull = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0) {
                    pull += available.y
                    if (pull > threshold) {
                        pull = 0f
                        close()
                    }
                } else {
                    pull = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pull = 0f
                return Velocity.Zero
            }
        }
    }
}

/** Time and date text that follow the minute, the 24-hour setting and time-zone changes. */
data class NowText(val time: String, val date: String)

@Composable
fun rememberNow(): NowText {
    val context = androidx.compose.ui.platform.LocalContext.current
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) { changes++ }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val now by produceState(java.time.LocalDateTime.now(), changes) {
        while (true) {
            value = java.time.LocalDateTime.now()
            kotlinx.coroutines.delay(1_000L * (60 - value.second).coerceAtLeast(1))
        }
    }
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    return NowText(
        now.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH)),
        now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.ENGLISH)),
    )
}
