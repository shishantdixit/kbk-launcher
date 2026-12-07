package com.kbk.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** One launcher theme (L-12, L-15). Text colours pass 4.5:1 on [ground] and [surface]. */
data class LauncherPalette(
    val id: String,
    val name: String,
    val light: Boolean,
    val ground: Color,
    val surface: Color,
    val line: Color,
    val text: Color,
    val quiet: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val faint: Color,
)

object LauncherThemes {
    val forest = LauncherPalette(
        "forest", "Forest", false,
        ground = Color(0xFF0F1211), surface = Color(0xFF1A1E1C), line = Color(0xFF2A302D),
        text = Color(0xFFEDF1EE), quiet = Color(0xFF9BA6A0), muted = Color(0xFF7E8A84),
        accent = Color(0xFF8BD6B6), onAccent = Color(0xFF0F1211), faint = Color(0xFF4A524E),
    )
    val midnight = LauncherPalette(
        "midnight", "Midnight", false,
        ground = Color(0xFF0D1120), surface = Color(0xFF171C2E), line = Color(0xFF262C42),
        text = Color(0xFFE8ECF7), quiet = Color(0xFF9DA6C0), muted = Color(0xFF7F88A3),
        accent = Color(0xFFA5BEFF), onAccent = Color(0xFF0D1120), faint = Color(0xFF454C66),
    )
    val black = LauncherPalette(
        "black", "Black", false,
        ground = Color(0xFF000000), surface = Color(0xFF121212), line = Color(0xFF242424),
        text = Color(0xFFFFFFFF), quiet = Color(0xFFA3A3A3), muted = Color(0xFF858585),
        accent = Color(0xFFF2B880), onAccent = Color(0xFF000000), faint = Color(0xFF474747),
    )
    val sand = LauncherPalette(
        "sand", "Sand", true,
        ground = Color(0xFFF4EFE6), surface = Color(0xFFE9E2D5), line = Color(0xFFD6CCBB),
        text = Color(0xFF2A2621), quiet = Color(0xFF5F574C), muted = Color(0xFF6F665A),
        accent = Color(0xFF8C4F24), onAccent = Color(0xFFFFFFFF), faint = Color(0xFFB3A897),
    )
    val mist = LauncherPalette(
        "mist", "Mist", true,
        ground = Color(0xFFEEF2F1), surface = Color(0xFFE0E7E5), line = Color(0xFFC9D4D1),
        text = Color(0xFF1B2321), quiet = Color(0xFF4F5C58), muted = Color(0xFF63706C),
        accent = Color(0xFF1F6F5C), onAccent = Color(0xFFFFFFFF), faint = Color(0xFFA7B4B0),
    )

    val all: List<LauncherPalette> = listOf(forest, midnight, black, sand, mist)

    fun byId(id: String): LauncherPalette = all.firstOrNull { it.id == id } ?: forest
}

val LocalLauncherPalette = staticCompositionLocalOf { LauncherThemes.forest }

/** The current theme's colours, read inside composables. */
object LauncherColors {
    val ground: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.ground
    val surface: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.surface
    val line: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.line
    val text: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.text
    val quiet: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.quiet
    val muted: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.muted
    val accent: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.accent
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.onAccent
    val faint: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.faint
}

@Composable
fun LauncherTheme(palette: LauncherPalette = LauncherThemes.forest, content: @Composable () -> Unit) {
    val p = palette
    val scheme = if (p.light) {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent,
            secondary = p.accent, background = p.ground, onBackground = p.text, surface = p.ground, onSurface = p.text,
            onSurfaceVariant = p.quiet, surfaceContainer = p.surface, surfaceContainerHigh = p.line, outline = p.line,
        )
    } else {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent,
            secondary = p.accent, background = p.ground, onBackground = p.text, surface = p.ground, onSurface = p.text,
            onSurfaceVariant = p.quiet, surfaceContainer = p.surface, surfaceContainerHigh = p.line, outline = p.line,
        )
    }
    CompositionLocalProvider(LocalLauncherPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Text size choice (L-12): small, medium, large. */
data class LauncherType(val favourite: TextUnit, val row: TextUnit, val rowHeight: Int)

fun launcherType(size: Int): LauncherType = when (size) {
    0 -> LauncherType(22.sp, 18.sp, 46)
    2 -> LauncherType(30.sp, 24.sp, 58)
    else -> LauncherType(26.sp, 21.sp, 52)
}
