package com.printcost3d.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.printcost3d.data.ThemeMode

object Neon {
    val Cyan = Color(0xFF00E5FF)
    val Violet = Color(0xFF7C4DFF)
    val Magenta = Color(0xFFFF2BD6)
    val Lime = Color(0xFF76FF7A)
    val Amber = Color(0xFFFFC547)
    val Red = Color(0xFFFF5370)
    val SpaceBlack = Color(0xFF04060E)
    val Navy = Color(0xFF0A1024)
}

@Immutable
data class HoloColors(
    val isDark: Boolean,
    val background: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorderAlpha: Float,
    val textPrimary: Color,
    val textMuted: Color,
    val grid: Color,
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color
) {
    val neonBrush: Brush get() = Brush.linearGradient(listOf(accent, accent2, accent3))
    val chartPalette: List<Color>
        get() = listOf(accent, accent2, accent3, Neon.Amber, Neon.Lime, Color(0xFF40C4FF), Color(0xFFFF8A65), Color(0xFFB388FF), Color(0xFF64FFDA))
}

private val DarkHolo = HoloColors(
    isDark = true,
    background = Neon.SpaceBlack,
    glassFill = Color(0x99101A36),
    glassFillStrong = Color(0xE60D152C),
    glassBorderAlpha = 0.85f,
    textPrimary = Color(0xFFE8F3FF),
    textMuted = Color(0xFF93A6C9),
    grid = Neon.Cyan,
    accent = Neon.Cyan,
    accent2 = Neon.Violet,
    accent3 = Neon.Magenta,
    positive = Neon.Lime,
    negative = Neon.Red,
    warning = Neon.Amber
)

private val LightHolo = HoloColors(
    isDark = false,
    background = Color(0xFFEDF2FB),
    glassFill = Color(0xB3FFFFFF),
    glassFillStrong = Color(0xF2FFFFFF),
    glassBorderAlpha = 0.7f,
    textPrimary = Color(0xFF0B1430),
    textMuted = Color(0xFF4A5878),
    grid = Color(0xFF5E35B1),
    accent = Color(0xFF00838F),
    accent2 = Color(0xFF5E35B1),
    accent3 = Color(0xFFAD1A8A),
    positive = Color(0xFF1B8A3A),
    negative = Color(0xFFC62828),
    warning = Color(0xFFB26A00)
)

val LocalHolo = staticCompositionLocalOf { DarkHolo }

/** true si les animations doivent être réduites (réglage système ou réglage de l'app). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun PrintCostTheme(
    mode: ThemeMode,
    reduceMotionSetting: Boolean,
    textScale: Float,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val holo = if (dark) DarkHolo else LightHolo
    val scheme = if (dark) {
        darkColorScheme(
            primary = holo.accent,
            onPrimary = Color(0xFF00121A),
            secondary = holo.accent2,
            onSecondary = Color.White,
            tertiary = holo.accent3,
            onTertiary = Color.White,
            background = holo.background,
            onBackground = holo.textPrimary,
            surface = Color(0xFF0B1226),
            onSurface = holo.textPrimary,
            surfaceVariant = Color(0xFF141E3A),
            onSurfaceVariant = holo.textMuted,
            surfaceContainer = Color(0xFF0E162E),
            surfaceContainerHigh = Color(0xFF121B36),
            surfaceContainerHighest = Color(0xFF17213F),
            outline = Color(0xFF3A4A70),
            outlineVariant = Color(0xFF243152),
            error = holo.negative
        )
    } else {
        lightColorScheme(
            primary = holo.accent,
            onPrimary = Color.White,
            secondary = holo.accent2,
            onSecondary = Color.White,
            tertiary = holo.accent3,
            onTertiary = Color.White,
            background = holo.background,
            onBackground = holo.textPrimary,
            surface = Color(0xFFF7F9FE),
            onSurface = holo.textPrimary,
            surfaceVariant = Color(0xFFE2E8F5),
            onSurfaceVariant = holo.textMuted,
            outline = Color(0xFF8C9AB8),
            error = holo.negative
        )
    }
    val context = LocalContext.current
    val systemReduced = remember {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }
    val baseDensity = LocalDensity.current
    val density = Density(baseDensity.density, baseDensity.fontScale * textScale.coerceIn(0.8f, 1.6f))
    CompositionLocalProvider(
        LocalHolo provides holo,
        LocalReduceMotion provides (reduceMotionSetting || systemReduced),
        LocalDensity provides density
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
