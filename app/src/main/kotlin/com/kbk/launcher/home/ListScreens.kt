package com.kbk.launcher.home

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kbk.launcher.rules.LauncherRules
import com.kbk.launcher.rules.LauncherStatus
import com.kbk.launcher.ui.AppIcon
import com.kbk.launcher.ui.LauncherColors
import com.kbk.launcher.ui.formatDuration
import com.kbk.launcher.ui.formatShort
import com.kbk.launcher.ui.launcherType
import com.kbk.launcher.rules.AppCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** What a row can do when tapped or long-pressed. */
class RowActions(
    val open: (LauncherRow) -> Unit,
    val info: (LauncherRow) -> Unit,
    val uninstall: (LauncherRow) -> Unit,
    val toggleFavourite: (LauncherRow) -> Unit,
    val toggleHidden: (LauncherRow) -> Unit,
    val toggleLock: (LauncherRow) -> Unit,
    val moveTo: (LauncherRow, AppCategory?) -> Unit,
)

// ---------- Home (L-02, L-03, L-04, L-13) ----------

@Composable
fun LauncherHome(
    state: LauncherState,
    actions: RowActions,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
    onOpenDetox: () -> Unit,
    onClock: () -> Unit,
    onCalendar: () -> Unit,
    onNotifications: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    val type = launcherType(state.settings.textSize)
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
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
            .pointerInput(false) {
                detectTapGestures(
                    onDoubleTap = { if (false) onDoubleTap() },
                    onLongPress = { onSettings() },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, top = 40.dp, bottom = 16.dp)
            .testTag("launcher-home"),
    ) {
        Clock(onClock, onCalendar)
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.todayMs?.let { Chip("${formatDuration(it)} today · goal ${formatDuration(state.settings.dailyGoalMinutes * 60_000L)}", LauncherColors.text, onOpenDetox) }
            state.lockDay?.let { Chip("Day $it", LauncherColors.accent, onOpenDetox) }
        }
        Spacer(Modifier.weight(1f))
        if (state.favourites.isEmpty()) {
            Text("Long-press any app in All apps to add it here.", color = LauncherColors.quiet, fontSize = 15.sp)
        }
        state.favourites.forEach { row ->
            AppRow(row, actions, state, height = type.rowHeight + 6, fontSize = type.favourite, showUsage = false, isFavourite = true)
        }
        Column(Modifier.fillMaxWidth().padding(top = 22.dp).clickable(onClick = onAllApps).semantics { contentDescription = "All apps" }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(36.dp).height(4.dp).background(LauncherColors.faint, RoundedCornerShape(2.dp)))
            Spacer(Modifier.height(8.dp))
            Text("Swipe up or tap for all apps", color = LauncherColors.quiet, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Clock(onClock: () -> Unit, onCalendar: () -> Unit) {
    val context = LocalContext.current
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
    val now by produceState(LocalDateTime.now(), changes) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000L * (60 - value.second).coerceAtLeast(1))
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    Text(
        now.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)),
        fontSize = 76.sp,
        fontWeight = FontWeight.Light,
        color = LauncherColors.text,
        modifier = Modifier.semantics { contentDescription = "Clock" }.clickable(onClick = onClock),
    )
    Text(
        now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)),
        fontSize = 17.sp,
        color = LauncherColors.quiet,
        modifier = Modifier.clickable(onClick = onCalendar),
    )
}

@Composable
private fun Chip(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        fontSize = 14.sp,
        modifier = Modifier
            .background(LauncherColors.surface, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

// ---------- One app row (L-08, L-09, L-10) ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    row: LauncherRow,
    actions: RowActions,
    state: LauncherState,
    height: Int,
    fontSize: androidx.compose.ui.unit.TextUnit,
    showUsage: Boolean,
    isFavourite: Boolean,
) {
    var menu by remember { mutableStateOf(false) }
    val s = state.settings
    val locked = row.status is LauncherStatus.Locked || row.status is LauncherStatus.Blocked
    val haptic = LocalHapticFeedback.current
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .height(height.dp)
                .combinedClickable(
                    onClick = { actions.open(row) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (s.icons) {
                AppIcon(row.app.packageName, Modifier.size(28.dp), greyscale = s.greyscale)
                Spacer(Modifier.width(14.dp))
            }
            Text(
                row.app.label,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                color = if (locked) LauncherColors.muted else LauncherColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Trailing(row, showUsage && s.showUsage)
        }
        AppMenu(row, state, actions, isFavourite, expanded = menu, onDismiss = { menu = false })
    }
}

@Composable
private fun Trailing(row: LauncherRow, showUsage: Boolean) {
    when (val st = row.status) {
        LauncherStatus.Locked -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = LauncherColors.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Locked", color = LauncherColors.muted, fontSize = 14.sp)
        }
        is LauncherStatus.Blocked -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = LauncherColors.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(st.label, color = LauncherColors.muted, fontSize = 14.sp, maxLines = 1)
        }
        is LauncherStatus.Unlocked -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = LauncherColors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(formatLeft(st.minutesLeft), color = LauncherColors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        LauncherStatus.Open -> if (showUsage && row.usageMs >= 60_000) {
            Text(formatShort(row.usageMs), color = LauncherColors.quiet, fontSize = 14.sp)
        }
    }
}

private fun formatLeft(minutes: Long): String = when {
    minutes < 60 -> "${minutes}m left"
    minutes < 24 * 60 -> "${minutes / 60}h ${minutes % 60}m left"
    else -> "1 day left"
}

// ---------- All apps, alphabet strip, search (L-05, L-06, L-07) ----------

private sealed interface ListItem {
    data class Header(val letter: Char) : ListItem
    data class App(val row: LauncherRow) : ListItem
}

@Composable
fun AllApps(state: LauncherState, actions: RowActions, onBack: () -> Unit, onSettings: () -> Unit) {
    val type = launcherType(state.settings.textSize)
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val sections = remember(state.rows) { LauncherRules.sections(state.rows) { it.app.label } }
    val items = remember(sections) { sections.flatMap { (letter, rows) -> listOf(ListItem.Header(letter)) + rows.map { ListItem.App(it) } } }
    val headerIndex = remember(items) { items.withIndex().filter { it.value is ListItem.Header }.associate { (it.value as ListItem.Header).letter to it.index } }
    val results = remember(query, state.rows) { LauncherRules.search(state.rows, query) { it.app.label } }
    var active by remember { mutableStateOf<Int?>(null) }
    var stripHeight by remember { mutableIntStateOf(0) }
    val pullThreshold = with(LocalDensity.current) { 96.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    val pullToClose = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0) {
                    pull += available.y
                    if (pull > pullThreshold) {
                        pull = 0f
                        onBack()
                    }
                } else {
                    pull = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pull = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().testTag("launcher-all-apps")) {
        Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ALL APPS", color = LauncherColors.quiet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Launcher settings", tint = LauncherColors.quiet) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(pullToClose).padding(start = 28.dp, end = if (query.isBlank()) 8.dp else 28.dp),
                ) {
                    if (query.isNotBlank()) {
                        if (results.isEmpty()) item { Text("No app matches \"$query\"", color = LauncherColors.quiet, modifier = Modifier.padding(top = 16.dp)) }
                        items(results, key = { "r" + it.app.key }) { row ->
                            AppRow(row, actions, state, type.rowHeight, type.row, showUsage = true, isFavourite = row in state.favourites)
                        }
                    } else {
                        items(items, key = { if (it is ListItem.Header) "h${it.letter}" else "a" + (it as ListItem.App).row.app.key }) { item ->
                            when (item) {
                                is ListItem.Header -> Text(
                                    item.letter.toString(),
                                    color = LauncherColors.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                                )
                                is ListItem.App -> AppRow(item.row, actions, state, type.rowHeight, type.row, showUsage = true, isFavourite = item.row in state.favourites)
                            }
                        }
                    }
                }
                if (query.isBlank()) {
                    AlphabetStrip(
                        available = headerIndex.keys,
                        active = active,
                        onHeight = { stripHeight = it },
                        onActive = { index ->
                            active = index
                            if (index != null) {
                                val target = LauncherRules.LETTERS.drop(index).firstNotNullOfOrNull { headerIndex[it] }
                                    ?: headerIndex.values.maxOrNull()
                                if (target != null) scope.launch { listState.scrollToItem(target) }
                            }
                        },
                    )
                }
            }
            val a = active
            if (a != null && stripHeight > 0) {
                val slot = stripHeight / LauncherRules.LETTERS.size
                val y = (slot * a + slot / 2) - with(LocalDensity.current) { 32.dp.toPx() }.roundToInt()
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(-with(this) { 88.dp.roundToPx() }, y) }
                        .size(64.dp)
                        .background(LauncherColors.surface, CircleShape)
                        .border(2.dp, LauncherColors.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(LauncherRules.LETTERS[a].toString(), color = LauncherColors.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
            }
        }
        SearchField(query, onChange = { query = it }, onGo = {
            results.firstOrNull()?.let { actions.open(it) }
        })
    }
}

@Composable
private fun AlphabetStrip(available: Set<Char>, active: Int?, onHeight: (Int) -> Unit, onActive: (Int?) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val currentOnActive by rememberUpdatedState(onActive)
    val density = LocalDensity.current
    var height by remember { mutableIntStateOf(0) }
    Column(
        Modifier
            .width(40.dp)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .onSizeChanged {
                height = it.height
                onHeight(it.height)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = -1
                    fun at(y: Float) {
                        val index = LauncherRules.letterIndexAt(y, height.toFloat())
                        if (index != last) {
                            last = index
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnActive(index)
                        }
                    }
                    down.consume()
                    at(down.position.y)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        change.consume()
                        if (!change.pressed) break
                        at(change.position.y)
                    }
                    currentOnActive(null)
                }
            }
            .semantics { contentDescription = "Alphabet scroller" },
    ) {
        LauncherRules.LETTERS.forEachIndexed { i, c ->
            val scale = LauncherRules.waveScale(i, active)
            val shift = with(density) { (LauncherRules.waveShift(i, active) * 10).dp.toPx() }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    c.toString(),
                    fontSize = 11.sp,
                    fontWeight = if (i == active) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = when {
                        i == active -> LauncherColors.accent
                        active != null && scale > 1f -> LauncherColors.text
                        c in available -> LauncherColors.quiet
                        else -> LauncherColors.faint
                    },
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = -shift
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onGo: () -> Unit) {
    val focus = remember { FocusRequester() }
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search apps") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .focusRequester(focus)
            .testTag("launcher-search"),
    )
}

/** Long-press menu shared by the list and grid styles (L-10, L-16, C-01). */
@Composable
fun AppMenu(row: LauncherRow, state: LauncherState, actions: RowActions, isFavourite: Boolean, expanded: Boolean, onDismiss: () -> Unit) {
    val s = state.settings
    var moving by remember { mutableStateOf(false) }
    DropdownMenu(expanded = expanded && !moving, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("App info") }, onClick = { onDismiss(); actions.info(row) })
        if (!row.app.work) {
            val canAdd = isFavourite || state.favourites.size < LauncherRules.MAX_FAVOURITES
            DropdownMenuItem(
                text = { Text(if (isFavourite) "Remove from Home" else if (canAdd) "Add to Home" else "Home is full (6 apps)") },
                enabled = canAdd,
                onClick = { onDismiss(); actions.toggleFavourite(row) },
            )
            val locked = row.app.packageName in s.lockedPackages
            DropdownMenuItem(
                text = { Text(if (locked) "Take off the lock" else "Lock this app") },
                onClick = { onDismiss(); actions.toggleLock(row) },
            )
            DropdownMenuItem(text = { Text("Move to folder…") }, onClick = { moving = true })
            DropdownMenuItem(
                text = { Text(if (row.app.packageName in s.hidden) "Show in All apps" else "Hide from All apps") },
                onClick = { onDismiss(); actions.toggleHidden(row) },
            )
            val canUninstall = LauncherRules.canUninstall(row.status, strictRunning = false)
            DropdownMenuItem(
                text = { Text(if (canUninstall) "Uninstall" else "Uninstall (unlock it first)") },
                enabled = canUninstall,
                onClick = { onDismiss(); actions.uninstall(row) },
            )
        }
    }
    DropdownMenu(expanded = expanded && moving, onDismissRequest = { moving = false; onDismiss() }) {
        Text("Move ${row.app.label} to", color = LauncherColors.quiet, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        AppCategory.entries.forEach { c ->
            DropdownMenuItem(
                text = { Text(c.title + if (c == row.category) "  ✓" else "") },
                onClick = { moving = false; onDismiss(); actions.moveTo(row, c) },
            )
        }
        DropdownMenuItem(text = { Text("Automatic") }, onClick = { moving = false; onDismiss(); actions.moveTo(row, null) })
    }
}
