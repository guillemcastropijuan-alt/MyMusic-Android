package com.guillem.mymusic.data

import com.guillem.mymusic.t
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

@Serializable
data class Song(
    /** Ruta relativa dentro de la carpeta de música */
    val id: String,
    val title: String,
    val artist: String,
    val albumArtist: String? = null,
    val album: String,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val hasLyrics: Boolean? = null,
    val duration: Double = 0.0,
    val hasArtwork: Boolean = false,
    val fileSize: Long = 0,
    val modified: Double = 0.0,
    val addedAt: Double? = null,
    val metadataVersion: Int? = null,
) {
    /** Canciones del móvil: la ruta completa. Las de la carpeta de la app: ruta dentro de ella. */
    val file: File get() = Paths.fileFor(id)
    /** Está en la memoria del móvil (no es una copia dentro de la app) */
    val isOnDevice: Boolean get() = id.startsWith("/")
    /** Archivo .lrc con el mismo nombre que la canción (si existe) */
    val lrcFile: File get() = File(file.parentFile, file.nameWithoutExtension + ".lrc")
    /** Clave para agrupar álbumes: mismo nombre y mismo artista de álbum */
    val albumKey: String get() = album.lowercase() + "|" + (albumArtist ?: "").lowercase()
    val added: Double get() = addedAt ?: modified
}

@Serializable
data class Playlist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val songIDs: List<String> = emptyList(),
    /** Orden elegido ("title:asc"…). null = manual. Las canciones nuevas se colocan en su sitio. */
    val sort: String? = null,
)

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val songs: List<Song>,
) {
    val coverSong: Song? get() = songs.firstOrNull { it.hasArtwork } ?: songs.firstOrNull()
    val year: Int? get() = songs.mapNotNull { it.year }.minOrNull()
}

data class ArtistEntry(
    val id: String,
    val name: String,
    val songs: List<Song>,
    val albums: List<Album>,
) {
    val coverSong: Song? get() = songs.firstOrNull { it.hasArtwork } ?: songs.firstOrNull()
}

data class SongGroup(
    val id: String,
    val title: String,
    val songs: List<Song>,
) {
    val coverSong: Song? get() = songs.firstOrNull { it.hasArtwork } ?: songs.firstOrNull()
}

enum class GroupKind {
    GENRE, YEAR;

    val title: String get() = if (this == GENRE) t("Géneros") else t("Por año")
}

/** Una escucha registrada */
data class PlayEvent(val date: Long, val songID: String, val seconds: Double)

/** Pestañas posibles (cuáles se ven y en qué orden se elige en Ajustes › Personalización) */
@Serializable
enum class AppTab {
    queue, nowPlaying, albums, artists, genres, lists, search, settings;

    val title: String
        get() = when (this) {
            queue -> t("Cola")
            nowPlaying -> t("Sonando")
            albums -> t("Álbumes")
            artists -> t("Artistas")
            genres -> t("Géneros")
            lists -> t("Biblioteca")
            search -> t("Buscar")
            settings -> t("Ajustes")
        }
}

// MARK: - Editor de etiquetas

@Serializable
enum class TagField {
    title, artist, albumArtist, album, discNumber, trackNumber, year, genre;

    val label: String
        get() = when (this) {
            title -> t("Título")
            artist -> t("Artista")
            albumArtist -> t("Artista del álbum")
            album -> t("Álbum")
            discNumber -> t("Nº de disco")
            trackNumber -> t("Nº de pista")
            year -> t("Año")
            genre -> t("Género")
        }

    val isNumber: Boolean get() = this == trackNumber || this == discNumber || this == year

    fun value(song: Song): String = when (this) {
        title -> song.title
        artist -> song.artist
        albumArtist -> song.albumArtist ?: ""
        album -> song.album
        discNumber -> song.discNumber?.toString() ?: ""
        trackNumber -> song.trackNumber?.toString() ?: ""
        year -> song.year?.toString() ?: ""
        genre -> song.genre ?: ""
    }
}

/** Correcciones guardadas para una canción (lo que no está puesto se lee del archivo) */
@Serializable
data class TagOverride(val values: Map<String, String> = emptyMap()) {
    fun apply(song: Song): Song {
        var s = song
        for ((k, v) in values) {
            s = when (k) {
                "title" -> s.copy(title = v)
                "artist" -> s.copy(artist = v)
                "albumArtist" -> s.copy(albumArtist = v)
                "album" -> s.copy(album = v)
                "discNumber" -> s.copy(discNumber = v.toIntOrNull())
                "trackNumber" -> s.copy(trackNumber = v.toIntOrNull())
                "year" -> s.copy(year = v.toIntOrNull())
                "genre" -> s.copy(genre = v)
                else -> s
            }
        }
        return s
    }
}

/** Orden natural para ver un grupo: álbum, nº de pista y título */
fun List<Song>.sortedForBrowsing(): List<Song> = sortedWith { a, b ->
    if (a.album != b.album) Text.compare(a.album, b.album) else a.compareInAlbum(b)
}

fun Song.compareInAlbum(other: Song): Int {
    val d1 = discNumber ?: 1
    val d2 = other.discNumber ?: 1
    if (d1 != d2) return d1.compareTo(d2)
    val t1 = trackNumber
    val t2 = other.trackNumber
    return when {
        t1 != null && t2 != null && t1 != t2 -> t1.compareTo(t2)
        t1 != null && t2 == null -> -1
        t1 == null && t2 != null -> 1
        else -> Text.compare(title, other.title)
    }
}

/** 125 -> "2:05"   7400 -> "2:03:20" */
fun Double.mmss(): String {
    if (!isFinite() || this < 0) return "0:00"
    val s = toInt()
    return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    else String.format("%d:%02d", s / 60, s % 60)
}
