package com.guillem.mymusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import java.io.File

/** Caché en memoria de las carátulas (y de su color principal) */
object ArtworkCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt().coerceIn(24 shl 20, 96 shl 20)) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val colors = HashMap<String, Color>()
    private val missing = HashSet<String>()

    fun file(song: Song): File = Paths.artworkFile(song.id)

    /** Carátula de una canción (null si no tiene) — leerla en segundo plano */
    fun bitmap(song: Song): Bitmap? {
        if (!song.hasArtwork) return null
        return load(song.id, Paths.artworkFile(song.id))
    }

    fun cached(key: String): Bitmap? = cache.get(key)

    /**
     * Carátula al tamaño en que se ve: 0 = listas (pequeña), 1 = cuadrícula, 2 = grande.
     * Las pequeñas ocupan mucha menos memoria, así caben muchas más y las listas van fluidas.
     */
    fun sized(song: Song, level: Int): Bitmap? {
        if (!song.hasArtwork) return null
        if (level >= 2) return bitmap(song)
        val key = song.id + "#" + level
        cache.get(key)?.let { return it }
        synchronized(this) { if (key in missing) return null }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = if (level == 0) 2 else 1
        }
        val bmp = try { BitmapFactory.decodeFile(Paths.artworkFile(song.id).absolutePath, opts) } catch (_: Throwable) { null }
        if (bmp == null) { synchronized(this) { missing.add(key) }; return null }
        cache.put(key, bmp)
        return bmp
    }

    @Synchronized
    fun load(key: String, file: File): Bitmap? {
        cache.get(key)?.let { return it }
        if (key in missing) return null
        val bmp = try { BitmapFactory.decodeFile(file.absolutePath) } catch (_: Throwable) { null }
        if (bmp == null) { missing.add(key); return null }
        cache.put(key, bmp)
        return bmp
    }

    @Synchronized
    fun remove(key: String) {
        cache.remove(key)
        cache.remove("$key#0"); cache.remove("$key#1")
        missing.remove("$key#0"); missing.remove("$key#1")
        colors.remove(key)
        missing.remove(key)
    }

    /** Color ya calculado (sin esperar), o null */
    fun cachedColor(id: String): Color? = synchronized(this) { colors[id] }

    /** Deja listas las carátulas (pequeña y grande) y el color de unas canciones, para que salgan al instante */
    fun prefetch(songs: List<Song>) {
        for (s in songs) {
            if (!s.hasArtwork) continue
            sized(s, 0)
            bitmap(s)
            color(s)
        }
    }

    /** Color principal de la carátula (más saturado y con brillo medio, para fondos) */
    fun color(song: Song?): Color? {
        if (song == null) return null
        synchronized(this) { colors[song.id]?.let { return it } }
        val bmp = bitmap(song) ?: return null
        val one = Bitmap.createScaledBitmap(bmp, 1, 1, true)
        val p = one.getPixel(0, 0)
        val hsv = FloatArray(3)
        AColor.colorToHSV(p, hsv)
        hsv[1] = minOf(1f, hsv[1] * 1.35f + 0.05f)
        hsv[2] = hsv[2].coerceIn(0.32f, 0.7f)
        val c = Color(AColor.HSVToColor(hsv))
        synchronized(this) { colors[song.id] = c }
        return c
    }
}
