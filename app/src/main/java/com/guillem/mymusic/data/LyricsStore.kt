package com.guillem.mymusic.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import java.io.RandomAccessFile

data class LyricLine(val id: Int, val time: Double, val text: String)

data class Lyrics(val text: String, val source: Source, val synced: List<LyricLine>?) {
    enum class Source { custom, lrcFile, embedded }
}

/**
 * Letras: primero la que hayas escrito o descargado en la app, luego un .lrc
 * junto a la canción y por último la que lleva el propio archivo.
 */
object LyricsStore {
    private val folder: File get() = File(Paths.support, "Lyrics").apply { mkdirs() }

    fun customFile(songID: String) = File(folder, Paths.sha1(songID) + ".lrc")
    fun ignoreFile(songID: String) = File(folder, Paths.sha1(songID) + ".lrc.borrada")

    fun hasCustom(songID: String) = customFile(songID).exists()
    fun isDeleted(songID: String) = ignoreFile(songID).exists()

    /** Borra la letra (también deja de usar la que trae el archivo) para buscar otra */
    fun delete(songID: String) {
        customFile(songID).delete()
        ignoreFile(songID).writeText("")
    }

    suspend fun load(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        readText(customFile(song.id))?.let { return@withContext make(it, Lyrics.Source.custom) }
        if (isDeleted(song.id)) return@withContext null
        readText(song.lrcFile)?.let { return@withContext make(it, Lyrics.Source.lrcFile) }
        embedded(song.file)?.let { return@withContext make(it, Lyrics.Source.embedded) }
        null
    }

    /** Guarda tu versión de la letra (si está vacía, se borra y vuelve a la del archivo) */
    fun saveCustom(text: String, songID: String) {
        val f = customFile(songID)
        if (text.isBlank()) f.delete() else {
            f.writeText(text)
            ignoreFile(songID).delete()
            // Y también dentro del archivo de la canción, para que viaje con ella
            // (si el sistema pide permiso, se hace luego desde Ajustes, todas de una vez)
            if (EmbeddedLyricsWriter.isEnabled) {
                val song = com.guillem.mymusic.App.library.allSongs.firstOrNull { it.id == songID }
                if (song != null && EmbeddedLyricsWriter.supports(song)) com.guillem.mymusic.App.scope.launch {
                    // No se toca el archivo mientras suena: se espera a que pase a otra canción
                    while (com.guillem.mymusic.App.player.current?.id == songID) kotlinx.coroutines.delay(3000)
                    runCatching { EmbeddedLyricsWriter.write(com.guillem.mymusic.App.instance, text, song) }
                }
            }
        }
    }

    /** Convierte líneas con tiempo a formato LRC */
    fun makeLRC(lines: List<Pair<Double?, String>>): String = lines.joinToString("\n") { (t, text) ->
        if (t == null) text else {
            val m = (t / 60).toInt()
            val s = t - m * 60
            String.format(java.util.Locale.US, "[%02d:%05.2f]", m, s) + text
        }
    }

    /** Texto sin las marcas de tiempo */
    fun plainText(text: String): String = text.lines().joinToString("\n") { raw ->
        var line = raw.trim()
        while (line.startsWith("[")) {
            val close = line.indexOf(']')
            if (close < 0 || parseTimestamp(line.substring(1, close)) == null) break
            line = line.substring(close + 1)
        }
        line.trim()
    }

    // MARK: - Búsqueda en internet (LRCLIB, gratis y sin cuenta)

    @Serializable
    private data class LrclibResult(val syncedLyrics: String? = null, val plainLyrics: String? = null)

    suspend fun fetchOnline(song: Song): String? {
        val base = "https://lrclib.net/api/"
        val artist = if (song.artist == "Artista desconocido") "" else song.artist
        // 1) Búsqueda exacta por título, artista, álbum y duración
        if (artist.isNotEmpty() && song.duration > 0) {
            val url = base + "get?track_name=${Net.enc(song.title)}&artist_name=${Net.enc(artist)}" +
                "&album_name=${Net.enc(song.album)}&duration=${Math.round(song.duration)}"
            Net.text(url)?.let { body ->
                runCatching { Store.json.decodeFromString(LrclibResult.serializer(), body) }.getOrNull()?.let { best(it) }?.let { return it }
            }
        }
        // 2) Búsqueda más amplia por título y artista
        var url = base + "search?track_name=${Net.enc(song.title)}"
        if (artist.isNotEmpty()) url += "&artist_name=${Net.enc(artist)}"
        val body = Net.text(url) ?: return null
        val list = runCatching {
            Store.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(LrclibResult.serializer()), body)
        }.getOrNull() ?: return null
        return list.firstNotNullOfOrNull { best(it) }
    }

    private fun best(r: LrclibResult): String? = listOf(r.syncedLyrics, r.plainLyrics).firstOrNull { !it.isNullOrBlank() }

    // MARK: - Utilidades

    private fun readText(f: File): String? {
        if (!f.exists()) return null
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return null
        val text = runCatching {
            val dec = Charsets.UTF_8.newDecoder()
            dec.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        }.getOrElse { String(bytes, Charsets.ISO_8859_1) }
        return text.takeIf { it.isNotBlank() }
    }

    private fun make(text: String, source: Lyrics.Source) = Lyrics(text, source, parseLRC(text))

    /** Lee líneas tipo "[01:23.45]texto" (admite varias marcas por línea) */
    fun parseLRC(text: String): List<LyricLine>? {
        val entries = ArrayList<Pair<Double, String>>()
        for (raw in text.lines()) {
            var line = raw.trim()
            val times = ArrayList<Double>()
            while (line.startsWith("[")) {
                val close = line.indexOf(']')
                if (close < 0) break
                val t = parseTimestamp(line.substring(1, close)) ?: break
                times.add(t)
                line = line.substring(close + 1)
            }
            val lyric = line.trim()
            for (t in times) entries.add(t to lyric)
        }
        if (entries.size < 3) return null
        return entries.sortedBy { it.first }.mapIndexed { i, (t, s) -> LyricLine(i, t, s) }
    }

    /** "01:23.45" o "1:23" -> 83.45 */
    private fun parseTimestamp(tag: String): Double? {
        val parts = tag.split(':')
        if (parts.size != 2) return null
        val m = parts[0].toDoubleOrNull() ?: return null
        val s = parts[1].replace(',', '.').toDoubleOrNull() ?: return null
        return m * 60 + s
    }

    // MARK: - Letra incrustada (etiqueta USLT de ID3 en los mp3)

    fun embedded(file: File): String? = try {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(10)
            if (raf.read(header) != 10 || header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
            val version = header[3].toInt()
            val size = synchsafe(header, 6)
            if (size <= 0 || size > 30_000_000) return null
            val tag = ByteArray(size)
            raf.readFully(tag)
            var pos = 0
            if ((header[5].toInt() and 0x40) != 0 && version >= 3) {
                // Cabecera extendida
                val ext = if (version == 4) synchsafe(tag, 0) else int32(tag, 0) + 4
                pos += ext
            }
            while (pos + 10 <= tag.size) {
                val id = String(tag, pos, 4, Charsets.ISO_8859_1)
                if (id[0] == '\u0000') break
                val fsize = if (version == 4) synchsafe(tag, pos + 4) else int32(tag, pos + 4)
                if (fsize <= 0 || pos + 10 + fsize > tag.size) break
                if (id == "USLT") {
                    decodeUSLT(tag, pos + 10, fsize)?.let { if (it.isNotBlank()) return it }
                }
                pos += 10 + fsize
            }
            null
        }
    } catch (_: Exception) {
        null
    }

    private fun synchsafe(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0x7f) shl 21) or ((b[o + 1].toInt() and 0x7f) shl 14) or ((b[o + 2].toInt() and 0x7f) shl 7) or (b[o + 3].toInt() and 0x7f)

    private fun int32(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xff) shl 24) or ((b[o + 1].toInt() and 0xff) shl 16) or ((b[o + 2].toInt() and 0xff) shl 8) or (b[o + 3].toInt() and 0xff)

    private fun decodeUSLT(b: ByteArray, start: Int, len: Int): String? {
        val end = start + len
        val enc = b[start].toInt()
        var p = start + 4 // codificación + idioma
        val wide = enc == 1 || enc == 2
        // Salta la descripción (termina en 0 o 00 00)
        if (wide) {
            while (p + 1 < end && !(b[p].toInt() == 0 && b[p + 1].toInt() == 0)) p += 2
            p += 2
        } else {
            while (p < end && b[p].toInt() != 0) p++
            p += 1
        }
        if (p >= end) return null
        val charset = when (enc) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return String(b, p, end - p, charset).trimEnd('\u0000')
    }
}
