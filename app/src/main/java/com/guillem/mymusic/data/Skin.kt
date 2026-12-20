package com.guillem.mymusic.data

import com.guillem.mymusic.App
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.util.UUID

/**
 * Diseño completo de la interfaz. No es solo el color: cambia la barra de pestañas,
 * el mini reproductor, Sonando, las filas, la cuadrícula de álbumes y la biblioteca.
 */
@Serializable
enum class Skin {
    original, spotify, appleMusic, musicolet, vinyl;

    val label: String
        get() = when (this) {
            original -> t("Original")
            spotify -> tf("Diseño %lld", 1)
            appleMusic -> tf("Diseño %lld", 2)
            musicolet -> tf("Diseño %lld", 3)
            vinyl -> tf("Diseño %lld", 4)
        }

    val subtitle: String
        get() = when (this) {
            original -> t("El diseño de My Music")
            spotify -> t("Oscuro, verde, botón blanco grande")
            appleMusic -> t("Cristal, barra flotante, rojo")
            musicolet -> t("Pestañas de texto arriba, compacto")
            vinyl -> t("Discos que giran, todo redondo")
        }

    val accent: AccentChoice
        get() = when (this) {
            original, appleMusic -> AccentChoice.rojo
            spotify -> AccentChoice.verde
            musicolet -> AccentChoice.naranja
            vinyl -> AccentChoice.morado
        }

    enum class TabBarStyle { bar, floating, textUnderline, dots, spotify }

    val tabBar: TabBarStyle
        get() = when (this) {
            original -> TabBarStyle.bar
            spotify -> TabBarStyle.spotify
            appleMusic -> TabBarStyle.floating
            musicolet -> TabBarStyle.textUnderline
            vinyl -> TabBarStyle.dots
        }

    enum class MiniStyle { card, spotify, pill, flat, round }

    val mini: MiniStyle
        get() = when (this) {
            original -> MiniStyle.card
            spotify -> MiniStyle.spotify
            appleMusic -> MiniStyle.pill
            musicolet -> MiniStyle.flat
            vinyl -> MiniStyle.round
        }

    /** Tamaño de la carátula en las filas (dp) */
    val rowArtwork: Int get() = when (this) { musicolet -> 40; appleMusic, vinyl -> 46; else -> 48 }

    /** Redondeo de la carátula en las filas (dp); 999 = redonda */
    val rowCorner: Int get() = when (this) { spotify -> 3; appleMusic -> 6; musicolet -> 4; vinyl -> 999; original -> 8 }

    enum class RowTrailing { duration, more, none }

    val rowTrailing: RowTrailing
        get() = when (this) {
            original, musicolet -> RowTrailing.duration
            spotify, appleMusic -> RowTrailing.more
            vinyl -> RowTrailing.none
        }

    /** Debajo del título: "artista · álbum" o solo el artista */
    val rowShowsAlbum: Boolean get() = this == original || this == musicolet

    val albumCorner: Int get() = when (this) { original -> 10; spotify -> 4; appleMusic -> 8; musicolet -> 2; vinyl -> 999 }
    val albumShadow: Boolean get() = this == original || this == appleMusic
    val rowTitleBold: Boolean get() = this == spotify

    /** Lo que cambia además del diseño en sí (themeMode: 0 auto, 1 claro, 2 oscuro) */
    fun apply(p: DesignPrefs): Pair<DesignPrefs, Int> {
        val d = DesignPrefs()
        return when (this) {
            original -> p.copy(skin = this, backgroundTint = null, albumColumns = d.albumColumns, largeTitles = d.largeTitles,
                tintedPlayer = d.tintedPlayer, showTabLabels = d.showTabLabels, tabBarAtTop = d.tabBarAtTop) to 0
            spotify -> p.copy(skin = this, backgroundTint = null, albumColumns = 2, largeTitles = true, tintedPlayer = true,
                showTabLabels = true, tabBarAtTop = false) to 2
            appleMusic -> p.copy(skin = this, backgroundTint = null, albumColumns = 2, largeTitles = true, tintedPlayer = true,
                showTabLabels = true, tabBarAtTop = false) to 0
            musicolet -> p.copy(skin = this, backgroundTint = null, albumColumns = 3, largeTitles = false, tintedPlayer = true,
                showTabLabels = true, tabBarAtTop = true) to 2
            vinyl -> p.copy(skin = this, backgroundTint = null, albumColumns = 3, largeTitles = true, tintedPlayer = true,
                showTabLabels = false, tabBarAtTop = false) to 0
        }
    }
}

/** Cómo se ordena la cuadrícula de Álbumes */
enum class AlbumSort {
    name, artist, year, added, plays, lastPlayed, songs;

    val label: String
        get() = when (this) {
            name -> t("Nombre")
            artist -> t("Artista")
            year -> t("Año")
            added -> t("Fecha en que se agregó")
            plays -> t("Reproducciones")
            lastPlayed -> t("Última reproducción")
            songs -> t("Número de canciones")
        }

    val isText: Boolean get() = this == name || this == artist

    /** Lo normal para cada uno: A→Z, o lo más nuevo / más escuchado primero */
    val defaultAscending: Boolean get() = isText

    fun sorted(albums: List<Album>, ascending: Boolean, playCounts: Map<String, Int>, lastPlayed: Map<String, Long>): List<Album> {
        fun number(a: Album): Double = when (this) {
            year -> (a.year ?: 0).toDouble()
            added -> a.songs.maxOfOrNull { it.added } ?: 0.0
            plays -> a.songs.sumOf { playCounts[it.id] ?: 0 }.toDouble()
            lastPlayed -> a.songs.mapNotNull { lastPlayed[it.id] }.maxOrNull()?.toDouble() ?: 0.0
            songs -> a.songs.size.toDouble()
            else -> 0.0
        }
        data class K(val album: Album, val num: Double, val text: String, val index: Int)
        val keyed = albums.mapIndexed { i, a -> K(a, if (isText) 0.0 else number(a), if (this == artist) a.artist else a.name, i) }
        val cmp = Comparator<K> { a, b ->
            if (isText) {
                val r = Text.compare(a.text, b.text)
                if (r != 0) return@Comparator if (ascending) r else -r
                if (this == artist) {
                    val ya = a.album.year ?: 0; val yb = b.album.year ?: 0
                    if (ya != yb) return@Comparator ya.compareTo(yb)
                    val r2 = Text.compare(a.album.name, b.album.name)
                    if (r2 != 0) return@Comparator r2
                }
            } else if (a.num != b.num) {
                return@Comparator if (ascending) a.num.compareTo(b.num) else b.num.compareTo(a.num)
            }
            a.index.compareTo(b.index)
        }
        return keyed.sortedWith(cmp).map { it.album }
    }
}

/** Un diseño guardado: todo Personalización tal y como estaba */
@Serializable
data class SavedDesign(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val prefs: DesignPrefs,
    val accent: String,
    val timeLeft: Boolean,
    val themeMode: Int = 0,
    val created: Long = System.currentTimeMillis(),
)

object SavedDesigns {
    fun load(): List<SavedDesign> = runCatching {
        Store.json.decodeFromString<List<SavedDesign>>(App.settings.getString("savedDesigns", "[]"))
    }.getOrDefault(emptyList())

    fun save(list: List<SavedDesign>) = App.settings.putString("savedDesigns", Store.json.encodeToString(list))
}
