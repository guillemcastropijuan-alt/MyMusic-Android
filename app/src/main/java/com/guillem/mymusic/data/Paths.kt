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

    fun fileFor(id: String): File = if (id.startsWith("/")) File(id) else File(music, id)

    fun audioPermission(): String =
        if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
        else android.Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasAudioPermission(context: Context): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(context, audioPermission()) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /**
     * Toda la música que ya hay en el móvil (Descargas, Música, tarjeta SD…), sin copiarla:
     * se lee directamente de donde está. Se saltan tonos de llamada, alarmas y notificaciones.
     */
    fun scanDevice(context: Context): List<AudioFile> {
        if (!hasAudioPermission(context)) return emptyList()
        val out = ArrayList<AudioFile>()
        val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(
            android.provider.MediaStore.Audio.Media.DATA,
            android.provider.MediaStore.Audio.Media.SIZE,
            android.provider.MediaStore.Audio.Media.DATE_MODIFIED,
        )
        val where = "${android.provider.MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${android.provider.MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND ${android.provider.MediaStore.Audio.Media.IS_ALARM} = 0"
        try {
            context.contentResolver.query(uri, cols, where, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    val f = File(path)
                    if (f.extension.lowercase() !in audioExtensions) continue
                    // Lo que hay dentro de la carpeta de la app ya se lee aparte
                    if (path.startsWith(music.absolutePath)) continue
                    out.add(AudioFile(path, c.getLong(1), c.getLong(2).toDouble()))
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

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

    val audioExtensions = setOf("mp3", "m4a", "m4b", "aac", "wav", "aif", "aiff", "flac", "mp4", "ogg", "opus", "oga", "wma", "3gp", "amr", "mka", "weba")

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

    /**
     * Guarda en segundo plano: preparar el JSON de colas largas (miles de canciones) en el hilo
     * de la pantalla la dejaba medio pillada al cambiar de canción. Si llegan varios guardados
     * seguidos del mismo archivo, solo se escribe el último.
     */
    inline fun <reified T> save(file: File, value: T) {
        val serializer = kotlinx.serialization.serializer<T>()
        enqueue(file) { json.encodeToString(serializer, value) }
    }

    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "store").apply { priority = Thread.MIN_PRIORITY } }
    private val pending = java.util.concurrent.ConcurrentHashMap<String, () -> String>()

    fun enqueue(file: File, encode: () -> String) {
        val key = file.absolutePath
        if (pending.put(key, encode) != null) return // ya había uno esperando: escribirá este
        writer.execute {
            val job = pending.remove(key) ?: return@execute
            try {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(job())
                tmp.renameTo(file)
            } catch (_: Throwable) {
            }
        }
    }
}
