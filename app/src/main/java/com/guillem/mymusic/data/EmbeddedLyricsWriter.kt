package com.guillem.mymusic.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.guillem.mymusic.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Escribe la letra DENTRO del archivo de audio (como Musicolet), para que viaje con la
 * canción a otra app u otro móvil:
 * - MP3: etiqueta ID3 «USLT» (si la letra va sincronizada, se guarda en formato LRC)
 * - M4A/AAC/ALAC: el campo de letra de iTunes (©lyr)
 * El archivo nuevo se prepara entero en memoria antes de tocar el original, así un fallo
 * al leerlo o al montarlo nunca deja la canción a medias.
 */
object EmbeddedLyricsWriter {
    enum class Result { ok, needsPermission, failed }

    val isEnabled: Boolean get() = App.settings.embedLyrics

    fun supports(song: Song) = song.file.extension.lowercase() in setOf("mp3", "m4a", "aac", "alac", "mp4")

    suspend fun write(context: Context, text: String, song: Song): Result = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty() || !supports(song)) return@withContext Result.failed
        val file = song.file
        val data = runCatching { file.readBytes() }.getOrNull() ?: return@withContext Result.failed
        val out = when (file.extension.lowercase()) {
            "mp3" -> mp3(data, clean)
            else -> m4a(data, clean)
        } ?: return@withContext Result.failed
        // 1) Directamente (canciones de la carpeta de la app, o móviles que lo dejan)
        if (writeFile(file, out)) return@withContext Result.ok
        // 2) A través de la galería de música del sistema (Android 11+: pide permiso una vez)
        val uri = contentUri(context, file) ?: return@withContext Result.failed
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(out) } ?: return@withContext Result.failed
            Result.ok
        } catch (_: SecurityException) {
            Result.needsPermission
        } catch (_: Exception) {
            Result.failed
        }
    }

    private fun writeFile(file: File, data: ByteArray): Boolean {
        if (!file.canWrite()) return false
        val temp = File(file.parentFile, "." + file.name + ".tmp")
        return try {
            temp.writeBytes(data)
            if (temp.renameTo(file)) true else { file.writeBytes(data); temp.delete(); true }
        } catch (_: Exception) {
            temp.delete()
            false
        }
    }

    /** La dirección de la canción en la galería de música del sistema */
    fun contentUri(context: Context, file: File): Uri? = try {
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        context.contentResolver.query(base, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media.DATA} = ?", arrayOf(file.absolutePath), null)?.use { c ->
            if (c.moveToFirst()) ContentUris.withAppendedId(base, c.getLong(0)) else null
        }
    } catch (_: Exception) { null }

    /** Pide al sistema permiso para cambiar estos archivos (una sola ventana para todos) */
    fun writeRequest(context: Context, uris: List<Uri>): android.app.PendingIntent? =
        if (Build.VERSION.SDK_INT >= 30 && uris.isNotEmpty()) MediaStore.createWriteRequest(context.contentResolver, uris) else null

    /** Lo que hace falta para que la pantalla pida el permiso del sistema */
    object Access {
        var launcher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>? = null
        private var pending: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

        /** Enseña la ventana del sistema y espera a que digas sí o no */
        suspend fun ask(intent: android.app.PendingIntent): Boolean {
            val l = launcher ?: return false
            val d = kotlinx.coroutines.CompletableDeferred<Boolean>()
            pending = d
            withContext(Dispatchers.Main) { l.launch(androidx.activity.result.IntentSenderRequest.Builder(intent.intentSender).build()) }
            return d.await()
        }

        fun done(ok: Boolean) { pending?.complete(ok); pending = null }
    }

    /** Guarda en sus archivos todas las letras de la app. Pide permiso una sola vez para todas. */
    suspend fun writeAll(context: Context, songs: List<Song>, progress: (Int, Int) -> Unit): Int {
        // La que está sonando se deja: cambiar el archivo mientras se oye la cortaría
        val playing = withContext(Dispatchers.Main) { App.player.current?.id }
        val todo = songs.filter { supports(it) && LyricsStore.hasCustom(it.id) && it.id != playing }
        var done = 0
        val blocked = ArrayList<Song>()
        for ((i, s) in todo.withIndex()) {
            val text = runCatching { LyricsStore.customFile(s.id).readText() }.getOrNull()
            if (text != null) when (write(context, text, s)) {
                Result.ok -> done++
                Result.needsPermission -> blocked.add(s)
                Result.failed -> {}
            }
            withContext(Dispatchers.Main) { progress(i + 1, todo.size) }
        }
        if (blocked.isNotEmpty()) {
            val uris = withContext(Dispatchers.IO) { blocked.mapNotNull { contentUri(context, it.file) } }
            val req = writeRequest(context, uris)
            if (req != null && Access.ask(req)) {
                for (s in blocked) {
                    val text = runCatching { LyricsStore.customFile(s.id).readText() }.getOrNull() ?: continue
                    if (write(context, text, s) == Result.ok) done++
                }
            }
        }
        return done
    }

    // MARK: - MP3 (ID3v2)

    private fun mp3(data: ByteArray, text: String): ByteArray? {
        val frames = ByteArrayOutputStream()
        var version = 3
        var audioStart = 0
        if (data.size >= 10 && data[0] == 'I'.code.toByte() && data[1] == 'D'.code.toByte() && data[2] == '3'.code.toByte()) {
            version = data[3].toInt()
            val flags = data[5].toInt() and 0xFF
            if (version != 3 && version != 4) return null
            // Con "unsynchronisation" el formato cambia byte a byte: mejor no tocarlo
            if (flags and 0x80 != 0) return null
            val tagSize = syncsafe(data, 6)
            audioStart = 10 + tagSize + if (flags and 0x10 != 0) 10 else 0
            if (audioStart > data.size) return null
            var pos = 10
            if (flags and 0x40 != 0) pos += if (version == 4) syncsafe(data, pos) else bigEndian(data, pos) + 4
            val end = 10 + tagSize
            // Se copian todas las etiquetas menos la letra antigua
            while (pos + 10 <= end) {
                if (data[pos].toInt() == 0) break // relleno
                val id = String(data, pos, 4, Charsets.ISO_8859_1)
                val size = if (version == 4) syncsafe(data, pos + 4) else bigEndian(data, pos + 4)
                val frameEnd = pos + 10 + size
                if (size < 0 || frameEnd > end) break
                if (id != "USLT") frames.write(data, pos, frameEnd - pos)
                pos = frameEnd
            }
        }
        // Nueva letra: UTF-16 con BOM, idioma "eng", sin descripción
        val body = ByteArrayOutputStream()
        body.write(0x01)
        body.write("eng".toByteArray(Charsets.ISO_8859_1))
        body.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0))
        body.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        body.write(text.toByteArray(Charsets.UTF_16LE))
        val b = body.toByteArray()
        frames.write("USLT".toByteArray(Charsets.ISO_8859_1))
        frames.write(if (version == 4) syncsafeBytes(b.size) else bigEndianBytes(b.size))
        frames.write(byteArrayOf(0, 0))
        frames.write(b)
        val f = frames.toByteArray()
        val padding = 1024
        val out = ByteArrayOutputStream(f.size + padding + data.size - audioStart + 10)
        out.write("ID3".toByteArray(Charsets.ISO_8859_1))
        out.write(byteArrayOf(version.toByte(), 0, 0))
        out.write(syncsafeBytes(f.size + padding))
        out.write(f)
        out.write(ByteArray(padding))
        out.write(data, audioStart, data.size - audioStart)
        return out.toByteArray()
    }

    private fun syncsafe(d: ByteArray, i: Int): Int {
        if (i + 3 >= d.size) return 0
        return (d[i].toInt() and 0x7F shl 21) or (d[i + 1].toInt() and 0x7F shl 14) or (d[i + 2].toInt() and 0x7F shl 7) or (d[i + 3].toInt() and 0x7F)
    }

    private fun bigEndian(d: ByteArray, i: Int): Int {
        if (i + 3 >= d.size) return 0
        return (d[i].toInt() and 0xFF shl 24) or (d[i + 1].toInt() and 0xFF shl 16) or (d[i + 2].toInt() and 0xFF shl 8) or (d[i + 3].toInt() and 0xFF)
    }

    private fun syncsafeBytes(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())
    private fun bigEndianBytes(n: Int) = byteArrayOf((n shr 24 and 0xFF).toByte(), (n shr 16 and 0xFF).toByte(), (n shr 8 and 0xFF).toByte(), (n and 0xFF).toByte())

    // MARK: - M4A (iTunes ©lyr)

    private class Atom(val type: String, val start: Int, val header: Int, val size: Int) {
        val end get() = start + size
        val bodyStart get() = start + header
    }

    /** Cajas (átomos) seguidas entre from y to */
    private fun atoms(d: ByteArray, from: Int, to: Int): List<Atom>? {
        val out = ArrayList<Atom>()
        var pos = from
        while (pos + 8 <= to) {
            var size = bigEndian(d, pos).toLong()
            val type = String(d, pos + 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L) {
                if (pos + 16 > to) return null
                var s = 0L
                for (k in 0 until 8) s = (s shl 8) or (d[pos + 8 + k].toLong() and 0xFF)
                size = s; header = 16
            } else if (size == 0L) size = (to - pos).toLong()
            if (size < header || pos + size > to) return null
            out.add(Atom(type, pos, header, size.toInt()))
            pos += size.toInt()
        }
        return out
    }

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 8)
        out.write(bigEndianBytes(payload.size + 8))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }

    private fun concat(parts: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(parts.sumOf { it.size })
        for (p in parts) out.write(p)
        return out.toByteArray()
    }

    private val LYR = "\u00A9lyr"

    private fun m4a(d: ByteArray, text: String): ByteArray? {
        val top = atoms(d, 0, d.size) ?: return null
        val moov = top.firstOrNull { it.type == "moov" } ?: return null
        if (moov.header != 8) return null
        val utf8 = text.toByteArray(Charsets.UTF_8)
        val dataAtom = atom("data", concat(listOf(byteArrayOf(0, 0, 0, 1, 0, 0, 0, 0), utf8)))
        val lyr = atom(LYR, dataAtom)

        fun children(a: Atom, skip: Int = 0) = atoms(d, a.bodyStart + skip, a.end)
        fun raw(a: Atom) = d.copyOfRange(a.start, a.end)

        fun newIlst(old: Atom?): ByteArray {
            val kids = old?.let { children(it) } ?: emptyList()
            return atom("ilst", concat(kids.filter { it.type != LYR }.map { raw(it) } + lyr))
        }
        val hdlr = atom("hdlr", concat(listOf(ByteArray(8), "mdir".toByteArray(), "appl".toByteArray(), ByteArray(9))))
        fun newMeta(old: Atom?): ByteArray? {
            if (old == null) return atom("meta", concat(listOf(ByteArray(4), hdlr, newIlst(null))))
            val kids = children(old, 4) ?: return null
            val ilst = kids.firstOrNull { it.type == "ilst" }
            val parts = ArrayList<ByteArray>()
            parts.add(d.copyOfRange(old.bodyStart, old.bodyStart + 4))
            if (kids.none { it.type == "hdlr" }) parts.add(hdlr)
            for (k in kids) parts.add(if (k.type == "ilst") newIlst(k) else raw(k))
            if (ilst == null) parts.add(newIlst(null))
            return atom("meta", concat(parts))
        }
        fun newUdta(old: Atom?): ByteArray? {
            if (old == null) return atom("udta", newMeta(null) ?: return null)
            val kids = children(old) ?: return null
            val parts = ArrayList<ByteArray>()
            var found = false
            for (k in kids) {
                if (k.type == "meta" && !found) { found = true; parts.add(newMeta(k) ?: return null) } else parts.add(raw(k))
            }
            if (!found) parts.add(newMeta(null) ?: return null)
            return atom("udta", concat(parts))
        }
        val moovKids = children(moov) ?: return null
        val parts = ArrayList<ByteArray>()
        var hasUdta = false
        for (k in moovKids) {
            if (k.type == "udta" && !hasUdta) { hasUdta = true; parts.add(newUdta(k) ?: return null) } else parts.add(raw(k))
        }
        if (!hasUdta) parts.add(newUdta(null) ?: return null)
        val newMoov = atom("moov", concat(parts))
        val delta = newMoov.size - moov.size

        // Si el audio va detrás de moov, se ha movido: se corrigen las posiciones de los trozos
        val mdatAfter = top.any { it.type == "mdat" && it.start > moov.start }
        if (delta != 0 && mdatAfter && !fixOffsets(newMoov, delta, moov.start)) return null

        return concat(listOf(d.copyOfRange(0, moov.start), newMoov, d.copyOfRange(moov.end, d.size)))
    }

    /** Suma delta a las posiciones (stco/co64) que apuntan detrás de moov */
    private fun fixOffsets(m: ByteArray, delta: Int, moovStart: Int): Boolean {
        fun walk(from: Int, to: Int): Boolean {
            val kids = atoms(m, from, to) ?: return false
            for (k in kids) when (k.type) {
                "trak", "mdia", "minf", "stbl" -> if (!walk(k.bodyStart, k.end)) return false
                "stco" -> {
                    val n = bigEndian(m, k.bodyStart + 4)
                    for (i in 0 until n) {
                        val p = k.bodyStart + 8 + i * 4
                        if (p + 4 > k.end) return false
                        val v = bigEndian(m, p).toLong() and 0xFFFFFFFFL
                        if (v > moovStart) {
                            val nv = v + delta
                            val bytes = bigEndianBytes(nv.toInt())
                            System.arraycopy(bytes, 0, m, p, 4)
                        }
                    }
                }
                "co64" -> {
                    val n = bigEndian(m, k.bodyStart + 4)
                    for (i in 0 until n) {
                        val p = k.bodyStart + 8 + i * 8
                        if (p + 8 > k.end) return false
                        var v = 0L
                        for (j in 0 until 8) v = (v shl 8) or (m[p + j].toLong() and 0xFF)
                        if (v > moovStart) {
                            val nv = v + delta
                            for (j in 0 until 8) m[p + j] = (nv shr (56 - 8 * j) and 0xFF).toByte()
                        }
                    }
                }
            }
            return true
        }
        return walk(8, m.size)
    }
}
