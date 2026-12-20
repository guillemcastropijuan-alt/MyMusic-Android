package com.guillem.mymusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.guillem.mymusic.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Niveles de calidad (de sonido o de carátula) */
enum class QualityTier { none, low, medium, good, high, lossless }

object Quality {
    /** Calidad estimada por los kbps del archivo (tamaño ÷ duración) */
    fun audioTier(s: Song): QualityTier {
        val ext = s.file.extension.lowercase()
        if (ext in setOf("flac", "wav", "aiff", "aif", "alac")) return QualityTier.lossless
        val bytes = s.file.length().takeIf { it > 0 } ?: s.fileSize
        if (s.duration <= 1 || bytes <= 0) return QualityTier.medium
        val kbps = bytes * 8.0 / s.duration / 1000
        if (ext == "m4a" && kbps > 600) return QualityTier.lossless // ALAC dentro de .m4a
        return when {
            kbps < 128 -> QualityTier.low
            kbps < 192 -> QualityTier.medium
            kbps < 256 -> QualityTier.good
            else -> QualityTier.high
        }
    }

    /** Resolución de la carátula de verdad (la guardada para la app es una miniatura) */
    fun artTier(s: Song): QualityTier {
        if (Paths.deletedArtworkMarker(s.id).exists() || !s.hasArtwork) return QualityTier.none
        // La que has puesto tú manda; luego la que va dentro del archivo; luego la de internet
        var px: Int? = null
        val custom = Paths.customArtworkFile(s.id)
        if (custom.exists()) px = pixels(custom.absolutePath)
        if (px == null) px = try {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(s.file.absolutePath)
                mmr.embeddedPicture?.let { data ->
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(data, 0, data.size, o)
                    minOf(o.outWidth, o.outHeight).takeIf { it > 0 }
                }
            } finally { mmr.release() }
        } catch (_: Throwable) { null }
        if (px == null) {
            val online = Paths.onlineArtworkFile(s.id)
            if (online.exists()) px = pixels(online.absolutePath)
        }
        val p = px ?: return QualityTier.none
        return when {
            p < 300 -> QualityTier.low
            p < 600 -> QualityTier.medium
            p < 1000 -> QualityTier.good
            else -> QualityTier.high
        }
    }

    private fun pixels(path: String): Int? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        return minOf(o.outWidth, o.outHeight).takeIf { it > 0 }
    }

    fun label(t: QualityTier): String = when (t) {
        QualityTier.none -> t("Sin carátula")
        QualityTier.low -> t("Baja")
        QualityTier.medium -> t("Media")
        QualityTier.good -> t("Buena")
        QualityTier.high -> t("Alta")
        QualityTier.lossless -> t("Sin pérdida")
    }

    fun detail(t: QualityTier, sound: Boolean): String = if (sound) when (t) {
        QualityTier.low -> t("Menos de 128 kbps")
        QualityTier.medium -> "128 – 191 kbps"
        QualityTier.good -> "192 – 255 kbps"
        QualityTier.high -> t("256 kbps o más")
        QualityTier.lossless -> "FLAC · ALAC · WAV"
        QualityTier.none -> ""
    } else when (t) {
        QualityTier.none -> t("No tienen imagen")
        QualityTier.low -> t("Menos de 300 px")
        QualityTier.medium -> "300 – 599 px"
        QualityTier.good -> "600 – 999 px"
        QualityTier.high -> t("1000 px o más")
        QualityTier.lossless -> ""
    }
}

/** Huella de una imagen: la foto reducida a 8×8 en color, para saber si dos carátulas son la misma */
class ArtworkFingerprint private constructor(private val values: DoubleArray) {
    /** 0 = iguales, 1 = totalmente distintas */
    fun distance(other: ArtworkFingerprint): Double {
        var sum = 0.0
        for (i in values.indices) sum += abs(values[i] - other.values[i])
        return sum / values.size
    }

    companion object {
        fun of(bmp: Bitmap?): ArtworkFingerprint? {
            if (bmp == null) return null
            val small = Bitmap.createScaledBitmap(bmp, 8, 8, true)
            val v = DoubleArray(8 * 8 * 3)
            var k = 0
            for (y in 0 until 8) for (x in 0 until 8) {
                val c = small.getPixel(x, y)
                v[k++] = ((c shr 16) and 0xFF) / 255.0
                v[k++] = ((c shr 8) and 0xFF) / 255.0
                v[k++] = (c and 0xFF) / 255.0
            }
            return ArtworkFingerprint(v)
        }

        fun ofFile(path: String): ArtworkFingerprint? =
            of(runCatching { BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull()
                ?: runCatching { BitmapFactory.decodeFile(path) }.getOrNull())
    }
}

/** Portadas de albumoftheyear.org: busca el álbum y coge la imagen grande de su página */
object AlbumOfTheYear {
    const val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private suspend fun html(url: String): String? {
        val r = Net.get(url, 20000, userAgent)
        return if (r.code == 200) r.body?.toString(Charsets.UTF_8) else null
    }

    suspend fun covers(artist: String, album: String): List<String> {
        val page = html("https://www.albumoftheyear.org/search/albums/?q=" + Net.enc("$artist $album")) ?: return emptyList()
        val links = Regex("""href="(/album/\d+-[^"]+\.php)"""").findAll(page).map { it.groupValues[1] }.distinct().take(2).toList()
        val out = ArrayList<String>()
        for (link in links) {
            val p = html("https://www.albumoftheyear.org$link") ?: continue
            val og = Regex("""property="og:image" content="([^"]+)"""").find(p)?.groupValues?.get(1)
                ?: Regex("""content="([^"]+)" property="og:image"""").find(p)?.groupValues?.get(1)
            if (og != null) out.add(og)
        }
        return out
    }
}

/** Mejorar carátulas de poca resolución */
object ArtworkUpgrader {
    /**
     * Busca la MISMA carátula que ya tiene este grupo de canciones (un álbum), pero en grande,
     * y la cambia solo si la nueva se parece de verdad a la que hay. Primero en Apple; si no,
     * en Album of the Year. Devuelve cuántas canciones ha mejorado.
     */
    suspend fun upgrade(songs: List<Song>, library: LibraryStore): Int {
        val first = songs.firstOrNull() ?: return 0
        val reference = withContext(Dispatchers.IO) { ArtworkFingerprint.ofFile(Paths.artworkFile(first.id).absolutePath) } ?: return 0
        val candidates = ArrayList<String>()
        val isLoose = first.album == "Álbum desconocido" || library.isSingle(first)
        val artist = library.splitArtists(first.albumArtist ?: first.artist).firstOrNull() ?: first.artist
        if (!isLoose) {
            OnlineFiller.throttle()
            candidates += ITunes.search("$artist ${Match.cleanAlbum(first.album)}", "album")
                .filter { Match.album(it.collectionName ?: "", first.album) }.mapNotNull { it.artworkUrl100 }
        }
        if (candidates.isEmpty()) {
            OnlineFiller.throttle()
            val songArtist = library.splitArtists(first.artist).firstOrNull() ?: first.artist
            candidates += ITunes.search("$songArtist ${first.title}", "song")
                .filter { Match.title(it.trackName ?: "", first.title) }.mapNotNull { it.artworkUrl100 }
        }
        val urls = candidates.distinct().take(4).map { it.replace("100x100bb", "1000x1000bb") }
        tryCandidates(urls, songs, reference, library)?.let { return it }
        if (!isLoose) {
            val aoty = AlbumOfTheYear.covers(artist, Match.cleanAlbum(first.album))
            tryCandidates(aoty, songs, reference, library)?.let { return it }
        }
        return 0
    }

    /** Descarga cada opción y se queda con la primera que sea la misma portada (y grande) */
    private suspend fun tryCandidates(urls: List<String>, songs: List<Song>, reference: ArtworkFingerprint, library: LibraryStore): Int? {
        val first = songs.firstOrNull() ?: return null
        for (url in urls) {
            val r = Net.get(url, 20000, AlbumOfTheYear.userAgent)
            val data = r.body ?: continue
            if (r.code != 200) continue
            val ok = withContext(Dispatchers.Default) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, o)
                if (minOf(o.outWidth, o.outHeight) < 600) return@withContext false
                val small = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = 4 })
                val fp = ArtworkFingerprint.of(small) ?: return@withContext false
                fp.distance(reference) < 0.11
            }
            if (!ok) continue
            val changed = withContext(Dispatchers.IO) {
                songs.filter { s ->
                    if (s.id != first.id) {
                        val p = ArtworkFingerprint.ofFile(Paths.artworkFile(s.id).absolutePath) ?: return@filter false
                        if (p.distance(reference) >= 0.08) return@filter false
                    }
                    val saved = MetadataReader.saveSquare(data, Paths.customArtworkFile(s.id), 1000)
                    if (saved) Paths.deletedArtworkMarker(s.id).delete()
                    saved
                }.map { it.id }
            }
            library.reload(changed)
            return changed.size
        }
        return null
    }
}
