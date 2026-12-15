package com.guillem.mymusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import java.io.File

/** Caché en memoria de las carátulas (y de su color principal) */
object ArtworkCache {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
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
        colors.remove(key)
        missing.remove(key)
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
