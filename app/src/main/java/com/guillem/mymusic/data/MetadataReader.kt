package com.guillem.mymusic.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream

/** Lee título, artista, álbum, pista, año, género, duración y carátula de un archivo */
object MetadataReader {
    /** Súbelo cuando se lean datos nuevos: obliga a releer las canciones ya guardadas */
    const val VERSION = 4

    fun read(file: Paths.AudioFile): Song {
        val f = File(Paths.music, file.relativePath)
        var title = f.nameWithoutExtension
        var artist: String? = null
        var albumArtist: String? = null
        var album: String? = null
        var track: Int? = null
        var disc: Int? = null
        var year: Int? = null
        var genre: String? = null
        var duration = 0.0
        var art: ByteArray? = null

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(f.absolutePath)
            fun get(key: Int) = mmr.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            get(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { title = it }
            artist = get(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            albumArtist = get(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            album = get(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            track = get(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.let(::firstNumber)?.takeIf { it > 0 }
            disc = get(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.let(::firstNumber)?.takeIf { it > 0 }
            year = get(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let(::parseYear)
                ?: get(MediaMetadataRetriever.METADATA_KEY_DATE)?.let(::parseYear)
            genre = get(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let(GenreNames::clean)
            duration = (get(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
            art = mmr.embeddedPicture
        } catch (_: Exception) {
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }

        val lrc = File(f.parentFile, f.nameWithoutExtension + ".lrc")
        val hasLyrics = lrc.exists()

        // Carátula en miniatura guardada en disco
        val id = file.relativePath
        val artFile = Paths.artworkFile(id)
        artFile.delete()
        var hasArtwork = false
        val custom = Paths.customArtworkFile(id)
        val deleted = Paths.deletedArtworkMarker(id).exists()
        if (deleted) {
            art = null
        } else if (custom.exists()) {
            hasArtwork = runCatching { custom.copyTo(artFile, true); true }.getOrDefault(false)
            art = null
        }
        if (!hasArtwork && art != null) {
            hasArtwork = saveThumbnail(art!!, artFile, 500)
        }
        if (!hasArtwork && !deleted) {
            val online = Paths.onlineArtworkFile(id)
            if (online.exists()) hasArtwork = runCatching { online.copyTo(artFile, true); true }.getOrDefault(false)
        }

        return Song(
            id = id,
            title = title,
            artist = artist ?: "Artista desconocido",
            albumArtist = albumArtist,
            album = album ?: "Álbum desconocido",
            trackNumber = track,
            discNumber = disc,
            year = year,
            genre = genre,
            hasLyrics = hasLyrics,
            duration = duration,
            hasArtwork = hasArtwork,
            fileSize = file.size,
            modified = file.modified,
            addedAt = null,
            metadataVersion = VERSION,
        )
    }

    private fun firstNumber(s: String): Int? = s.split('/').first().trim().toIntOrNull()

    /** "2019-05-03" -> 2019 */
    fun parseYear(s: String): Int? {
        var digits = ""
        for (ch in s) {
            if (ch in '0'..'9') {
                digits += ch
                if (digits.length == 4) break
            } else digits = ""
        }
        val y = if (digits.length == 4) digits.toIntOrNull() else null
        return y?.takeIf { it in 1900..2100 }
    }

    /** Reduce la imagen sin cargarla entera en memoria y la guarda en JPEG cuadrada */
    fun saveThumbnail(data: ByteArray, dest: File, maxSide: Int): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
        if (bmp == null) false else {
            val scaled = scaleDown(bmp, maxSide)
            FileOutputStream(dest).use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            true
        }
    } catch (_: Throwable) {
        false
    }

    private fun scaleDown(bmp: Bitmap, maxSide: Int): Bitmap {
        val side = maxOf(bmp.width, bmp.height)
        if (side <= maxSide) return bmp
        val k = maxSide.toFloat() / side
        return Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
    }

    /** Recorte cuadrado centrado (fotos de playlist o carátulas elegidas) */
    fun saveSquare(data: ByteArray, dest: File, side: Int): Boolean = try {
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
        if (bmp == null) false else {
            val s = minOf(bmp.width, bmp.height)
            val cropped = Bitmap.createBitmap(bmp, (bmp.width - s) / 2, (bmp.height - s) / 2, s, s)
            val out = if (s > side) Bitmap.createScaledBitmap(cropped, side, side, true) else cropped
            FileOutputStream(dest).use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            true
        }
    } catch (_: Throwable) {
        false
    }
}

/** Géneros estándar de ID3 (algunos archivos guardan "(17)" en vez de "Rock") */
object GenreNames {
    val list = listOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal",
        "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial",
        "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk",
        "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic",
        "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
        "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes",
        "Trailer", "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
    )

    fun id3(i: Int): String? = list.getOrNull(i)

    fun clean(raw: String): String? {
        var s = raw.trim()
        if (s.startsWith("(")) {
            val close = s.indexOf(')')
            if (close > 0) {
                val inner = s.substring(1, close)
                val rest = s.substring(close + 1).trim()
                if (rest.isNotEmpty()) s = rest
                else inner.toIntOrNull()?.let(::id3)?.let { s = it }
            }
        } else s.toIntOrNull()?.let(::id3)?.let { s = it }
        return s.ifEmpty { null }
    }
}
