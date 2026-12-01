package com.androidmanager.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidmanager.data.Prefs
import com.androidmanager.data.ThemeMode

val AccentPalette = listOf(
    0xFF1565C0L, 0xFF3949ABL, 0xFF6A1B9AL, 0xFFAD1457L, 0xFFC62828L, 0xFFEF6C00L,
    0xFFF9A825L, 0xFF2E7D32L, 0xFF00897BL, 0xFF00838FL, 0xFF6D4C41L, 0xFF546E7AL,
)

private val Ink = Color(0xFF101318)

fun schemeFromAccent(accent: Color, dark: Boolean, amoled: Boolean): ColorScheme {
    val onAccent = if (accent.luminance() > 0.55f) Color.Black else Color.White
    val tertiaryBase = lerp(accent, Color(0xFF00BFA5), 0.45f)
    return if (!dark) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = lerp(accent, Color.White, 0.80f),
            onPrimaryContainer = lerp(accent, Color.Black, 0.65f),
            secondary = lerp(accent, Color(0xFF5F6368), 0.45f),
            onSecondary = Color.White,
            secondaryContainer = lerp(accent, Color.White, 0.87f),
            onSecondaryContainer = lerp(accent, Color.Black, 0.70f),
            tertiary = tertiaryBase,
            onTertiary = Color.White,
            tertiaryContainer = lerp(tertiaryBase, Color.White, 0.82f),
            onTertiaryContainer = lerp(tertiaryBase, Color.Black, 0.65f),
            background = lerp(accent, Color.White, 0.97f),
            onBackground = Ink,
            surface = lerp(accent, Color.White, 0.97f),
            onSurface = Ink,
            surfaceVariant = lerp(accent, Color.White, 0.90f),
            onSurfaceVariant = Color(0xFF44474F),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(accent, Color.White, 0.95f),
            surfaceContainer = lerp(accent, Color.White, 0.93f),
            surfaceContainerHigh = lerp(accent, Color.White, 0.91f),
            surfaceContainerHighest = lerp(accent, Color.White, 0.88f),
            outline = Color(0xFF74777F),
            outlineVariant = lerp(accent, Color(0xFFC4C6D0), 0.75f),
        )
    } else {
        val base = if (amoled) Color.Black else lerp(accent, Color(0xFF111318), 0.93f)
        val light = lerp(accent, Color.White, 0.45f)
        darkColorScheme(
            primary = light,
            onPrimary = lerp(accent, Color.Black, 0.70f),
            primaryContainer = lerp(accent, Color.Black, 0.45f),
            onPrimaryContainer = lerp(accent, Color.White, 0.85f),
            secondary = lerp(accent, Color(0xFFBEC6DC), 0.6f),
            onSecondary = Color(0xFF283141),
            secondaryContainer = lerp(accent, Color(0xFF2C3240), 0.75f),
            onSecondaryContainer = lerp(accent, Color.White, 0.88f),
            tertiary = lerp(tertiaryBase, Color.White, 0.45f),
            onTertiary = lerp(tertiaryBase, Color.Black, 0.7f),
            tertiaryContainer = lerp(tertiaryBase, Color.Black, 0.5f),
            onTertiaryContainer = lerp(tertiaryBase, Color.White, 0.85f),
            background = base,
            onBackground = Color(0xFFE3E2E6),
            surface = base,
            onSurface = Color(0xFFE3E2E6),
            surfaceVariant = lerp(accent, Color(0xFF2E3038), 0.85f),
            onSurfaceVariant = Color(0xFFC4C6D0),
            surfaceContainerLowest = if (amoled) Color.Black else lerp(base, Color.Black, 0.4f),
            surfaceContainerLow = lerp(base, lerp(accent, Color(0xFF2A2D35), 0.85f), if (amoled) 0.35f else 0.5f),
            surfaceContainer = lerp(base, lerp(accent, Color(0xFF2A2D35), 0.85f), if (amoled) 0.5f else 0.7f),
            surfaceContainerHigh = lerp(accent, Color(0xFF2E3139), 0.86f),
            surfaceContainerHighest = lerp(accent, Color(0xFF363942), 0.86f),
            outline = Color(0xFF8E9099),
            outlineVariant = Color(0xFF44474F),
        )
    }
}

@Composable
fun AndroidManagerTheme(content: @Composable () -> Unit) {
    val mode by Prefs.themeMode.collectAsStateWithLifecycle()
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val amoled by Prefs.amoled.collectAsStateWithLifecycle()
    val accent by Prefs.accent.collectAsStateWithLifecycle()
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = remember(dark, dynamic, amoled, accent) {
        if (dynamic && Build.VERSION.SDK_INT >= 31) {
            val s = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (dark && amoled) s.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else s
        } else schemeFromAccent(Color(accent), dark, amoled)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
