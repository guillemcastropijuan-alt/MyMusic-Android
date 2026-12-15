package com.guillem.mymusic.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.guillem.mymusic.data.AppTab

/**
 * Iconos de la barra de pestañas, con el mismo estilo que en iPhone
 * (lista, play en círculo, pila de álbumes, micro, guitarra, notas, lupa y engranaje).
 */
object TabIcons {
    /** Pila de álbumes (cuadrado relleno con dos capas detrás) */
    val albumStack: ImageVector by lazy {
        ImageVector.Builder("albumStack", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                // Álbum de delante
                moveTo(6f, 8f); horizontalLineTo(18f)
                arcTo(3f, 3f, 0f, false, true, 21f, 11f); verticalLineTo(19f)
                arcTo(3f, 3f, 0f, false, true, 18f, 22f); horizontalLineTo(6f)
                arcTo(3f, 3f, 0f, false, true, 3f, 19f); verticalLineTo(11f)
                arcTo(3f, 3f, 0f, false, true, 6f, 8f); close()
                // Capa del medio
                moveTo(5.5f, 5f); horizontalLineTo(18.5f)
                arcTo(0.9f, 0.9f, 0f, false, true, 18.5f, 6.8f); horizontalLineTo(5.5f)
                arcTo(0.9f, 0.9f, 0f, false, true, 5.5f, 5f); close()
                // Capa de atrás
                moveTo(8f, 2f); horizontalLineTo(16f)
                arcTo(0.85f, 0.85f, 0f, false, true, 16f, 3.7f); horizontalLineTo(8f)
                arcTo(0.85f, 0.85f, 0f, false, true, 8f, 2f); close()
            }
        }.build()
    }

    /** Guitarra (géneros) */
    val guitar: ImageVector by lazy {
        ImageVector.Builder("guitar", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                // Cuerpo: parte baja grande y parte alta pequeña
                moveTo(9.2f, 10.2f)
                arcTo(3.6f, 3.6f, 0f, false, true, 14.6f, 12.4f)
                arcTo(4.9f, 4.9f, 0f, true, true, 4.6f, 18.6f)
                arcTo(4.9f, 4.9f, 0f, false, true, 9.2f, 10.2f)
                close()
                // Boca (agujero)
                moveTo(8.6f, 15.4f)
                arcTo(1.5f, 1.5f, 0f, true, false, 11.6f, 15.4f)
                arcTo(1.5f, 1.5f, 0f, true, false, 8.6f, 15.4f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                // Mástil
                moveTo(11.4f, 13.2f); lineTo(18.6f, 6.0f); lineTo(19.9f, 7.3f); lineTo(12.7f, 14.5f); close()
                // Clavijero
                moveTo(18.0f, 4.0f); lineTo(20.0f, 2.0f); lineTo(22.0f, 4.0f); lineTo(20.0f, 6.0f); lineTo(19.6f, 6.7f); lineTo(17.3f, 4.4f); close()
            }
        }.build()
    }

    fun forTab(tab: AppTab): ImageVector = when (tab) {
        AppTab.queue -> Icons.AutoMirrored.Rounded.List
        AppTab.nowPlaying -> Icons.Rounded.PlayCircle
        AppTab.albums -> albumStack
        AppTab.artists -> Icons.Rounded.Mic
        AppTab.genres -> guitar
        AppTab.lists -> Icons.AutoMirrored.Rounded.QueueMusic
        AppTab.search -> Icons.Rounded.Search
        AppTab.settings -> Icons.Rounded.Settings
    }
}
