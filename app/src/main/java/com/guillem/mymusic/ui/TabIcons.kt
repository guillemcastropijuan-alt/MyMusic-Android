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
                // Cuerpo: parte alta pequeña y parte baja grande
                moveTo(9.52f, 11.73f)
                arcTo(3.4f, 3.4f, 0f, true, true, 13.27f, 15.48f)
                arcTo(5.0f, 5.0f, 0f, true, true, 9.52f, 11.73f)
                close()
                // Boca (agujero)
                moveTo(8.9f, 15.8f)
                arcTo(1.6f, 1.6f, 0f, true, false, 12.1f, 15.8f)
                arcTo(1.6f, 1.6f, 0f, true, false, 8.9f, 15.8f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                // Mástil
                moveTo(12.2f, 13.2f); lineTo(19.0f, 6.4f); lineTo(20.1f, 7.5f); lineTo(13.3f, 14.3f); close()
                // Clavijero
                moveTo(18.3f, 4.3f); lineTo(20.3f, 2.3f); lineTo(22.2f, 4.2f); lineTo(20.2f, 6.2f); lineTo(19.9f, 6.8f); lineTo(17.7f, 4.9f); close()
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
