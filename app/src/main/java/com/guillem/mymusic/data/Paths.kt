package com.guillem.mymusic.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

object Paths {
    /** Carpeta de la música (Android/data/com.guillem.mymusic/files/My Music: se ve desde el ordenador) */
    lateinit var music: File
        private set
    /** Datos de la app (biblioteca, playlists, carátulas…) */
    lateinit var support: File
        private set

    fun init(context: Context) {
        val external = context.getExternalFilesDir(null)
        music = File(external ?: context.filesDir, "My Music").apply { mkdirs() }
        support = context.filesDir
    }

    private fun dir(name: String) = File(support, name).apply { mkdirs() }

    val libraryFile get() = File(support, "library.json")
    val playlistsFile get() = File(support, "playlists.json")
    val favoritesFile get() = File(support, "favorites.json")
    val tagOverridesFile get() = File(support, "etiquetas.json")
    val smartListsFile get() = File(support, "listas-inteligentes.json")
    val excludedFile get() = File(support, "excluidas.json")
    val queuesFile get() = File(support, "colas.json")
    val playsLog get() = File(support, "escuchas.log")

    val audioExtensions = setOf("mp3", "m4a", "m4b", "aac", "wav", "aif", "aiff", "flac", "mp4", "ogg", "opus", "oga", "wma", "3gp")

    fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun playlistCover(id: String) = File(dir("PlaylistCovers"), "$id.jpg")
    fun artworkFile(songID: String) = File(dir("Artwork"), sha1(songID) + ".jpg")
    fun customArtworkFile(songID: String) = File(dir("ArtworkCustom"), sha1(songID) + ".jpg")
    fun onlineArtworkFile(songID: String) = File(dir("ArtworkOnline"), sha1(songID) + ".jpg")
    fun onlineArtworkSource(songID: String) = File(dir("ArtworkOnline"), sha1(songID) + ".jpg.url")
    fun deletedArtworkMarker(songID: String) = File(dir("ArtworkCustom"), sha1(songID) + ".jpg.borrada")

    data class AudioFile(val relativePath: String, val size: Long, val modified: Double)

    /** Recorre la carpeta de música (con subcarpetas) buscando archivos de audio */
    fun scanAudioFiles(): List<AudioFile> {
        val base = music.canonicalFile
        val out = ArrayList<AudioFile>()
        base.walkTopDown()
            .onEnter { !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in audioExtensions }
            .forEach { f ->
                val rel = f.canonicalFile.relativeTo(base).path
                out.add(AudioFile(rel, f.length(), f.lastModified() / 1000.0))
            }
        return out
    }

    /** Evita sobrescribir: "canción.mp3" -> "canción 2.mp3" */
    fun uniqueDestination(fileName: String): File {
        var f = File(music, fileName)
        val base = f.nameWithoutExtension
        val ext = f.extension
        var n = 2
        while (f.exists()) {
            f = File(music, if (ext.isEmpty()) "$base $n" else "$base $n.$ext")
            n++
        }
        return f
    }
}

/** Guardar y leer JSON */
object Store {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    inline fun <reified T> load(file: File): T? = try {
        if (file.exists()) json.decodeFromString<T>(file.readText()) else null
    } catch (_: Exception) {
        null
    }

    inline fun <reified T> save(file: File, value: T) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(value))
            tmp.renameTo(file)
        } catch (_: Exception) {
        }
    }
}
