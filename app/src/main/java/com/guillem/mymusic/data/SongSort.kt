package com.guillem.mymusic.data

import com.guillem.mymusic.t

/** Formas de ordenar una lista de canciones (botón Ordenar de las playlists) */
enum class SongSort {
    title, album, artist, albumArtist, genre, duration, year, modified, added, lastPlayed, plays;

    val label: String
        get() = when (this) {
            title -> t("Título"); album -> t("Álbum"); artist -> t("Artista"); albumArtist -> t("Artista del álbum")
            genre -> t("Género"); duration -> t("Duración"); year -> t("Año"); modified -> t("Fecha de modificación")
            added -> t("Fecha en que se agregó"); lastPlayed -> t("Última reproducción"); plays -> t("Reproducciones")
        }

    val ascendingLabel: String
        get() = when (this) {
            plays -> t("Menos reproducidas primero")
            duration -> t("Más cortas primero")
            year, modified, added, lastPlayed -> t("Más antiguas primero")
            else -> t("A → Z")
        }

    val descendingLabel: String
        get() = when (this) {
            plays -> t("Más reproducidas primero")
            duration -> t("Más largas primero")
            year, modified, added, lastPlayed -> t("Más recientes primero")
            else -> t("Z → A")
        }

    private val isText get() = this == title || this == album || this == artist || this == albumArtist || this == genre

    fun sorted(songs: List<Song>, ascending: Boolean, playCounts: Map<String, Int>, lastPlayedDates: Map<String, Long>): List<Song> {
        fun text(s: Song) = when (this) {
            title -> s.title; album -> s.album; artist -> s.artist; albumArtist -> s.albumArtist ?: s.artist
            genre -> s.genre ?: ""; else -> ""
        }
        fun number(s: Song): Double = when (this) {
            duration -> s.duration; year -> (s.year ?: 0).toDouble(); modified -> s.modified; added -> s.added
            lastPlayed -> (lastPlayedDates[s.id] ?: 0L).toDouble(); plays -> (playCounts[s.id] ?: 0).toDouble(); else -> 0.0
        }
        return songs.withIndex().sortedWith { a, b ->
            val r = if (isText) Text.compare(text(a.value), text(b.value)) else number(a.value).compareTo(number(b.value))
            if (r != 0) return@sortedWith if (ascending) r else -r
            if (this == album || this == albumArtist) {
                val c = a.value.compareInAlbum(b.value)
                if (c != 0) return@sortedWith c
            }
            a.index - b.index
        }.map { it.value }
    }
}
