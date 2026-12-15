package com.guillem.mymusic.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.guillem.mymusic.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Fotos de artistas: se guardan en el móvil. Si hay internet (y está activado)
 * se buscan solas en Deezer (gratis, sin cuenta); también puedes elegir una tú.
 */
object ArtistPhotoStore {
    private val sp get() = App.instance.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** Cambia cuando llega o se cambia una foto (para refrescar las vistas) */
    var version by mutableIntStateOf(0)
        private set
    var autoDownload by mutableStateOf(sp.getBoolean("artistPhotosAuto", true))
        private set

    private val notFound: MutableSet<String> by lazy { (sp.getStringSet("artistPhotosNotFound", emptySet()) ?: emptySet()).toMutableSet() }
    private val removed: MutableSet<String> by lazy { (sp.getStringSet("artistPhotosRemoved", emptySet()) ?: emptySet()).toMutableSet() }
    private val inFlight = HashSet<String>()
    private val queue = ArrayDeque<String>()
    private var working = false

    private val folder get() = File(Paths.support, "ArtistPhotos").apply { mkdirs() }
    private fun key(name: String) = Match.normalize(name)
    fun file(name: String) = File(folder, Paths.sha1(key(name)) + ".jpg")

    fun setAuto(v: Boolean) {
        autoDownload = v
        sp.edit().putBoolean("artistPhotosAuto", v).apply()
    }

    private fun saveSets() {
        sp.edit().putStringSet("artistPhotosNotFound", notFound.toSet()).putStringSet("artistPhotosRemoved", removed.toSet()).apply()
    }

    /** Pide la foto si no la hay (solo si está activada la descarga automática) */
    fun request(name: String, force: Boolean = false) {
        val k = key(name)
        if ((!autoDownload && !force) || k.isEmpty() || name == "Artista desconocido" || k in inFlight ||
            k in notFound || k in removed || file(name).exists()) return
        inFlight.add(k)
        queue.addLast(name)
        if (!working) App.scope.launch { work() }
    }

    private suspend fun work() {
        working = true
        while (queue.isNotEmpty()) {
            val name = queue.removeFirst()
            val k = key(name)
            when (val r = Deezer.photo(name)) {
                is Deezer.Result.Found -> save(r.data, name)
                Deezer.Result.NotFound -> { notFound.add(k); saveSets() }
                Deezer.Result.NetworkError -> {} // sin internet: se volverá a intentar otro día
            }
            inFlight.remove(k)
            delay(150)
        }
        working = false
    }

    fun setCustom(data: ByteArray, name: String) {
        removed.remove(key(name)); saveSets()
        save(data, name)
    }

    fun remove(name: String) {
        file(name).delete()
        ArtworkCache.remove("artist:" + key(name))
        removed.add(key(name)); saveSets()
        version++
    }

    /** Vuelve a buscarla en internet (aunque antes no se encontrara o la quitaras) */
    fun searchAgain(name: String) {
        val k = key(name)
        notFound.remove(k); removed.remove(k); saveSets()
        file(name).delete()
        ArtworkCache.remove("artist:$k")
        version++
        request(name, force = true)
    }

    private fun save(data: ByteArray, name: String) {
        if (MetadataReader.saveSquare(data, file(name), 500)) {
            ArtworkCache.remove("artist:" + key(name))
            version++
        }
    }

    fun cacheKey(name: String) = "artist:" + key(name)
}

/** Deezer (API pública, gratis y sin cuenta) */
object Deezer {
    sealed interface Result {
        class Found(val data: ByteArray) : Result
        data object NotFound : Result
        data object NetworkError : Result
    }

    @Serializable private data class Artist(val name: String = "", val picture_xl: String? = null, val nb_fan: Int? = null)
    @Serializable private data class Response(val data: List<Artist> = emptyList())

    suspend fun photo(name: String): Result {
        val r = Net.get("https://api.deezer.com/search/artist?q=${Net.enc(name)}&limit=10")
        if (r.code != 200 || r.body == null) return Result.NetworkError
        val res = runCatching { Store.json.decodeFromString(Response.serializer(), r.body.toString(Charsets.UTF_8)) }.getOrNull() ?: return Result.NotFound
        // Solo nombres iguales (sin tildes ni mayúsculas); si hay varios, el más popular
        val target = Match.normalize(name)
        val pic = res.data.filter { Match.normalize(it.name) == target }.maxByOrNull { it.nb_fan ?: 0 }?.picture_xl
        // Deezer pone una silueta gris cuando no tiene foto: su enlace lleva "/artist//"
        if (pic == null || pic.contains("/artist//")) return Result.NotFound
        val img = Net.get(pic, 20000)
        return if (img.code == 200 && img.body != null) Result.Found(img.body) else Result.NetworkError
    }
}
