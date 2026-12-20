package com.guillem.mymusic.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Skin
import androidx.compose.ui.graphics.lerp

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

/** Diseño de toda la interfaz */
val LocalSkin = staticCompositionLocalOf { Skin.original }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = when (App.settings.themeMode) { 1 -> false; 2 -> true; else -> system }

    val accent = readableAccent(App.settings.accent.color, dark)
    val base = if (dark) Palette(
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
    // Fondo de color para toda la app: mezcla del fondo con el color elegido
    // (más fuerte en oscuro, suave en claro), como en el iPhone
    val tint = App.settings.prefs.backgroundChoice?.color
    val palette = if (tint == null) base else base.copy(
        background = lerp(base.background, tint, if (dark) 0.16f else 0.08f),
        grouped = lerp(base.grouped, tint, if (dark) 0.16f else 0.10f),
        card = lerp(base.card, tint, if (dark) 0.22f else 0.05f),
        bar = lerp(base.bar, tint, if (dark) 0.16f else 0.08f).copy(alpha = 1f),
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
    // Todo el texto y los iconos sin color propio usan el del tema (antes salían negros también en oscuro)
    MaterialTheme(colorScheme = scheme) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalPalette provides palette,
            LocalSkin provides App.settings.prefs.skin,
            androidx.compose.material3.LocalContentColor provides palette.primary,
        ) { content() }
    }
}
