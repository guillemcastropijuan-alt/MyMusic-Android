package com.guillem.mymusic.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.guillem.mymusic.App
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLDecoder

/**
 * Importar playlists .m3u / .m3u8 (las que exporta Musicolet y casi cualquier reproductor).
 * Cada línea es una canción: ruta completa, ruta relativa al .m3u o solo el nombre del archivo.
 * Se busca cada una en tu biblioteca por la ruta, por el final de la ruta, por el nombre del
 * archivo y, si nada de eso, por "artista - título" de la línea #EXTINF.
 */
object M3UImport {
    class Result(val name: String, val found: Int, val total: Int, val updated: Boolean)

    suspend fun import(context: Context, uris: List<Uri>): List<Result> {
        val out = ArrayList<Result>()
        for (uri in uris) {
            val parsed = withContext(Dispatchers.IO) {
                val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return@withContext null
                val name = displayName(context, uri)?.substringBeforeLast('.')?.trim()?.ifEmpty { null } ?: t("Playlist importada")
                name to match(decode(text))
            } ?: continue
            val (name, pair) = parsed
            val (ids, total) = pair
            if (total == 0) continue
            val library = App.library
            // Si ya tienes una playlist con ese nombre (exportada otra vez), se actualiza
            val existing = library.playlists.firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (existing != null) {
                library.setSongs(library.songsWithIDs(ids), existing.id)
            } else {
                val p = library.createPlaylist(name)
                library.add(ids, p.id)
            }
            out.add(Result(name, ids.size, total, existing != null))
        }
        return out
    }

    fun summary(results: List<Result>): String = when {
        results.isEmpty() -> t("No se ha encontrado ninguna canción en ese archivo.")
        results.size == 1 -> results[0].let {
            (if (it.updated) tf("«%@» actualizada", it.name) else tf("«%@» importada", it.name)) + " · " + tf("%lld de %lld canciones", it.found, it.total)
        }
        else -> tf("%lld playlists importadas", results.size) + " · " + tf("%lld de %lld canciones", results.sumOf { it.found }, results.sumOf { it.total })
    }

    private fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        // Los .m3u antiguos a veces van en Latin-1: si el UTF-8 sale roto, se lee así
        return (if (utf8.contains('\uFFFD')) String(bytes, Charsets.ISO_8859_1) else utf8).removePrefix("\uFEFF")
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun norm(s: String) = Text.fold(s).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Devuelve los ids encontrados (en orden, sin repetir) y cuántas canciones traía el archivo */
    private fun match(text: String): Pair<List<String>, Int> {
        val songs = App.library.songs
        val byPath = HashMap<String, Song>()
        val byName = HashMap<String, MutableList<Song>>()
        val byArtistTitle = HashMap<String, Song>()
        for (s in songs) {
            val path = s.file.absolutePath
            byPath[path.lowercase()] = s
            byName.getOrPut(s.file.name.lowercase()) { ArrayList() }.add(s)
            byArtistTitle.putIfAbsent(norm(s.artist) + "|" + norm(s.title), s)
            byArtistTitle.putIfAbsent("|" + norm(s.title), s)
        }
        val result = LinkedHashSet<String>()
        var total = 0
        var extinf: String? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF", ignoreCase = true)) extinf = line.substringAfter(',', "").trim()
                continue
            }
            total++
            var entry = line
            if (entry.startsWith("file://")) entry = runCatching { URLDecoder.decode(entry.removePrefix("file://"), "UTF-8") }.getOrDefault(entry.removePrefix("file://"))
            entry = entry.replace('\\', '/')
            val found = findSong(entry, extinf, byPath, byName, byArtistTitle)
            extinf = null
            if (found != null) result.add(found.id)
        }
        return result.toList() to total
    }

    private fun findSong(
        entry: String, extinf: String?,
        byPath: Map<String, Song>, byName: Map<String, List<Song>>, byArtistTitle: Map<String, Song>,
    ): Song? {
        // 1) Ruta completa
        byPath[entry.lowercase()]?.let { return it }
        // 2) Mismo nombre de archivo; si hay varios, el que comparte más carpetas del final
        val parts = entry.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        val fileName = parts.lastOrNull()?.lowercase() ?: return null
        val candidates = byName[fileName]
        if (!candidates.isNullOrEmpty()) {
            if (candidates.size == 1) return candidates[0]
            return candidates.maxByOrNull { s ->
                val sp = s.file.absolutePath.lowercase().split('/')
                var n = 0
                while (n < parts.size && n < sp.size && sp[sp.size - 1 - n] == parts[parts.size - 1 - n].lowercase()) n++
                n
            }
        }
        // 3) "Artista - Título" de #EXTINF (o del nombre del archivo)
        val label = extinf ?: fileName.substringBeforeLast('.')
        val dash = label.indexOf(" - ")
        if (dash > 0) {
            byArtistTitle[norm(label.substring(0, dash)) + "|" + norm(label.substring(dash + 3))]?.let { return it }
            byArtistTitle["|" + norm(label.substring(dash + 3))]?.let { return it }
        }
        return byArtistTitle["|" + norm(label)]
    }
}
