package com.guillem.mymusic.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.guillem.mymusic.App

/** Colores con aire de iPhone: negro de fondo en oscuro, grises agrupados */
data class Palette(
    val background: Color,
    val grouped: Color,
    val card: Color,
    val fill: Color,
    val separator: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val bar: Color,
    val dark: Boolean,
)

val LocalPalette = staticCompositionLocalOf {
    Palette(Color.Black, Color.Black, Color(0xFF1C1C1E), Color(0x33787880), Color(0x40FFFFFF), Color.White, Color(0x99EBEBF5), Color(0x4DEBEBF5), Color(0xF0121212), true)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = when (App.settings.themeMode) { 1 -> false; 2 -> true; else -> system }
    // Iconos de la barra de estado claros u oscuros según el fondo
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val c = androidx.core.view.WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
    }
    val accent = App.settings.accent.color
    val palette = if (dark) Palette(
        background = Color.Black,
        grouped = Color.Black,
        card = Color(0xFF1C1C1E),
        fill = Color(0x3D787880),
        separator = Color(0x33FFFFFF),
        primary = Color.White,
        secondary = Color(0x99EBEBF5),
        tertiary = Color(0x4DEBEBF5),
        bar = Color(0xF2161616),
        dark = true,
    ) else Palette(
        background = Color.White,
        grouped = Color(0xFFF2F2F7),
        card = Color.White,
        fill = Color(0x1F787880),
        separator = Color(0x29000000),
        primary = Color.Black,
        secondary = Color(0x993C3C43),
        tertiary = Color(0x4D3C3C43),
        bar = Color(0xF2F9F9F9),
        dark = false,
    )
    val scheme = if (dark) darkColorScheme(
        primary = accent, onPrimary = Color.White, background = palette.background, surface = palette.card,
        onBackground = palette.primary, onSurface = palette.primary, surfaceVariant = Color(0xFF2C2C2E),
        surfaceContainer = palette.card, surfaceContainerHigh = Color(0xFF2C2C2E), surfaceContainerLow = palette.card,
        onSurfaceVariant = palette.secondary, secondary = accent, tertiary = accent,
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White, background = palette.background, surface = palette.card,
        onBackground = palette.primary, onSurface = palette.primary, surfaceVariant = Color(0xFFE5E5EA),
        surfaceContainer = palette.card, surfaceContainerHigh = Color(0xFFF2F2F7), surfaceContainerLow = palette.card,
        onSurfaceVariant = palette.secondary, secondary = accent, tertiary = accent,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
