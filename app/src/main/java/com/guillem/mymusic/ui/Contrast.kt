package com.guillem.mymusic.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Ayudas para que el texto siempre se lea bien sobre cualquier fondo */

/** Oscurece el color hasta que el texto blanco encima se lea bien */
fun Color.darkenTo(maxLuminance: Float): Color {
    var c = this.copy(alpha = 1f)
    var i = 0
    while (c.luminance() > maxLuminance && i < 30) { c = lerp(c, Color.Black, 0.1f); i++ }
    return c
}

/** Aclara el color hasta que el texto negro encima se lea bien */
fun Color.lightenTo(minLuminance: Float): Color {
    var c = this.copy(alpha = 1f)
    var i = 0
    while (c.luminance() < minLuminance && i < 30) { c = lerp(c, Color.White, 0.1f); i++ }
    return c
}

/** Texto blanco o negro, el que más se lea sobre este fondo */
fun onColor(background: Color): Color = if (background.luminance() > 0.42f) Color.Black else Color.White

/** El color principal ajustado al fondo: los colores claros (amarillo, lima…) se oscurecen en modo claro */
fun readableAccent(c: Color, dark: Boolean): Color = if (dark) c.lightenTo(0.08f) else c.darkenTo(0.28f)

/** Fondo de color para poner texto blanco encima (reproductor, widget) */
fun Color.forWhiteText(): Color = darkenTo(0.16f)
