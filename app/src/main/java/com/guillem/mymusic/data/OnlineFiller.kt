package com.guillem.mymusic.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.guillem.mymusic.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.text.Normalizer
import kotlin.coroutines.coroutineContext

/**
 * Completa lo que falta (letras, año, género, nº de pista y carátula) usando internet.
 * Solo funciona cuando lo pides: la app sigue funcionando entera sin conexión.
 * Nunca cambia un dato que ya tienes: solo rellena huecos.
 */
object OnlineFiller {
    @Serializable
    data class Options(
        val lyrics: Boolean = true,
        val year: Boolean = true,
        val genre: Boolean = true,
        val track: Boolean = true,
        val artwork: Boolean = true,
        val retryNotFound: Boolean = false,
    )

    data class Missing(val lyrics: Int = 0, val year: Int = 0, val genre: Int = 0, val track: Int = 0, val artwork: Int = 0)
    data class Results(var lyrics: Int = 0, var year: Int = 0, var genre: Int = 0, var track: Int = 0, var artwork: Int = 0) {
        val total get() = lyrics + year + genre + track + artwork
    }

    private val sp get() = App.instance.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var options by mutableStateOf(
        sp.getString("onlineOptions", null)?.let { runCatching { Store.json.decodeFromString(Options.serializer(), it) }.getOrNull() } ?: Options()
    )
        private set
    var isRunning by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    var current by mutableStateOf("")
        private set
    var results by mutableStateOf(Results())
        private set
    var finished by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set

    private var job: Job? = null
    private val triedFile get() = File(Paths.support, "online_intentados.json")
    private val tried: MutableSet<String> by lazy {
        (Store.load<Set<String>>(triedFile) ?: emptySet()).toMutableSet()
    }
    private var lastITunes = 0L

    fun changeOptions(o: Options) {
        options = o
        sp.edit().putString("onlineOptions", Store.json.encodeToString(Options.serializer(), o)).apply()
    }

    private fun saveTried() = Store.save(triedFile, tried.toSet())

    // MARK: - Qué falta

    fun needsLyrics(s: Song) = !LyricsStore.hasCustom(s.id) && (s.hasLyrics != true || LyricsStore.isDeleted(s.id))

    fun missing(songs: List<Song>): Missing {
        var l = 0; var y = 0; var g = 0; var t = 0; var a = 0
        for (s in songs) {
            if (needsLyrics(s)) l++
            if (s.year == null) y++
            if (s.genre == null) g++
            if (s.trackNumber == null) t++
            if (!s.hasArtwork) a++
        }
        return Missing(l, y, g, t, a)
    }

    // MARK: - Empezar / parar

    fun start(library: LibraryStore) {
        if (isRunning) return
        isRunning = true
        finished = false
        offline = false
        results = Results()
        done = 0
        current = ""
        job = App.scope.launch {
            try { run(library) } finally {
                isRunning = false
                finished = true
                current = ""
                saveTried()
                App.player.updateLibrary(library.songs)
            }
        }
    }

    fun stop() { job?.cancel() }

    private fun wasTried(key: String) = !options.retryNotFound && key in tried

    private suspend fun run(library: LibraryStore) {
        val o = options
        val songs = library.songs
        val unknownAlbum = "Álbum desconocido"
        val res = Results()

        val albumGroups = LinkedHashMap<String, MutableList<Song>>()
        val loose = ArrayList<Song>()
        for (s in songs) {
            val wants = (o.year && s.year == null) || (o.genre && s.genre == null) || (o.track && s.trackNumber == null) || (o.artwork && !s.hasArtwork)
            if (!wants) continue
            if (s.album == unknownAlbum || s.album.equals(library.singlesName, true)) loose.add(s)
            else albumGroups.getOrPut(s.albumKey) { ArrayList() }.add(s)
        }
        // Usa todas las canciones del álbum, no solo las incompletas, para casar mejor
        val albumJobs = albumGroups.values.map { g -> songs.filter { it.albumKey == g[0].albumKey } }
            .filter { !wasTried("album:" + it[0].albumKey) }
        val looseJobs = loose.filter { !wasTried("song:" + it.id) }
        val lyricJobs = if (o.lyrics) songs.filter { needsLyrics(it) && !wasTried("lyrics:" + it.id) } else emptyList()
        total = albumJobs.size + looseJobs.size + lyricJobs.size

        // Comprueba que hay internet antes de empezar
        if (total > 0 && Net.get("https://itunes.apple.com/search?term=test&limit=1", 10000).code == 0) {
            offline = true
            return
        }

        val pending = HashMap<String, Map<TagField, String>>()
        val artworkIDs = HashSet<String>()
        suspend fun flush() {
            if (pending.isEmpty() && artworkIDs.isEmpty()) return
            library.fillMissing(HashMap(pending), HashSet(artworkIDs))
            pending.clear(); artworkIDs.clear()
        }

        // 1) Álbumes
        for ((n, group) in albumJobs.withIndex()) {
            if (!coroutineContext.isActive) break
            val first = group[0]
            current = first.album
            val artist = library.splitArtists(first.albumArtist ?: first.artist).firstOrNull() ?: first.artist
            val album = iTunesAlbum(artist, first.album)
            if (album != null) {
                val tracks = if (o.track && group.any { it.trackNumber == null }) iTunesTracks(album.collectionId) else emptyList()
                val art = if (o.artwork && group.any { !it.hasArtwork } && !isRejected(album.artworkUrl100)) downloadArtwork(album.artworkUrl100) else null
                for (s in group) {
                    val f = HashMap<TagField, String>()
                    if (o.year && s.year == null) album.year?.let { f[TagField.year] = "$it"; res.year++ }
                    if (o.genre && s.genre == null) album.primaryGenreName?.let { f[TagField.genre] = it; res.genre++ }
                    if (o.track && s.trackNumber == null) {
                        val tr = tracks.firstOrNull { Match.title(it.trackName ?: "", s.title) }
                        tr?.trackNumber?.let { num ->
                            f[TagField.trackNumber] = "$num"
                            if (s.discNumber == null && (tr.discCount ?: 1) > 1) tr.discNumber?.let { f[TagField.discNumber] = "$it" }
                            res.track++
                        }
                    }
                    if (f.isNotEmpty()) pending[s.id] = f
                    if (art != null && !s.hasArtwork && saveArtwork(art, s.id, album.artworkUrl100)) { artworkIDs.add(s.id); res.artwork++ }
                }
            }
            tried.add("album:" + first.albumKey)
            done++
            results = res.copy()
            if (n % 10 == 9) { flush(); saveTried() }
        }

        // 2) Canciones sueltas (singles o sin álbum)
        for ((n, s) in looseJobs.withIndex()) {
            if (!coroutineContext.isActive) break
            current = s.title
            val artist = library.splitArtists(s.artist).firstOrNull() ?: s.artist
            val t = iTunesSong(artist, s.title)
            if (t != null) {
                val f = HashMap<TagField, String>()
                if (o.year && s.year == null) t.year?.let { f[TagField.year] = "$it"; res.year++ }
                if (o.genre && s.genre == null) t.primaryGenreName?.let { f[TagField.genre] = it; res.genre++ }
                if (f.isNotEmpty()) pending[s.id] = f
                val url = t.artworkUrl100
                if (o.artwork && !s.hasArtwork && url != null && !isRejected(url)) {
                    downloadArtwork(url)?.let { if (saveArtwork(it, s.id, url)) { artworkIDs.add(s.id); res.artwork++ } }
                }
            }
            tried.add("song:" + s.id)
            done++
            results = res.copy()
            if (n % 10 == 9) { flush(); saveTried() }
        }
        flush()

        // 3) Letras (LRCLIB)
        for ((n, s) in lyricJobs.withIndex()) {
            if (!coroutineContext.isActive) break
            current = s.title
            LyricsStore.fetchOnline(s)?.let { LyricsStore.saveCustom(it, s.id); res.lyrics++ }
            tried.add("lyrics:" + s.id)
            done++
            results = res.copy()
            if (n % 50 == 49) saveTried()
            delay(300)
        }
        results = res.copy()
    }

    // MARK: - iTunes (gratis, sin cuenta; ~20 consultas por minuto)

    internal suspend fun throttle() {
        val wait = 3200 - (System.currentTimeMillis() - lastITunes)
        if (wait > 0) delay(wait)
        lastITunes = System.currentTimeMillis()
    }

    private suspend fun iTunesAlbum(artist: String, album: String): ITunes.Item? {
        throttle()
        return ITunes.search("$artist ${Match.cleanAlbum(album)}", "album")
            .firstOrNull { Match.album(it.collectionName ?: "", album) && Match.artist(it.artistName ?: "", artist) }
    }

    private suspend fun iTunesTracks(collectionID: Long?): List<ITunes.Track> {
        if (collectionID == null) return emptyList()
        throttle()
        return ITunes.lookupTracks(collectionID)
    }

    private suspend fun iTunesSong(artist: String, title: String): ITunes.Item? {
        throttle()
        return ITunes.search("$artist $title", "song")
            .firstOrNull { Match.title(it.trackName ?: "", title) && Match.artist(it.artistName ?: "", artist) }
    }

    // MARK: - Carátulas

    private suspend fun downloadArtwork(small: String?): ByteArray? {
        if (small == null) return null
        val r = Net.get(small.replace("100x100bb", "600x600bb"), 20000)
        val data = r.body ?: return null
        if (r.code != 200) return null
        val ok = withContext(Dispatchers.Default) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, o)
            o.outWidth > 0
        }
        return if (ok) data else null
    }

    private fun saveArtwork(data: ByteArray, songID: String, source: String?): Boolean = try {
        val dest = Paths.onlineArtworkFile(songID)
        dest.writeBytes(data)
        if (source != null) Paths.onlineArtworkSource(songID).writeText(source)
        Paths.deletedArtworkMarker(songID).delete()
        true
    } catch (_: Exception) { false }

    // MARK: - Carátulas descartadas

    fun reject(url: String) {
        val set = (sp.getStringSet("rejectedArtwork", emptySet()) ?: emptySet()) + url
        sp.edit().putStringSet("rejectedArtwork", set).apply()
    }

    fun isRejected(url: String?): Boolean = url != null && (sp.getStringSet("rejectedArtwork", emptySet()) ?: emptySet()).contains(url)

    /** Busca otra carátula para estas canciones (un álbum o una canción), sin repetir las borradas */
    suspend fun findArtwork(songs: List<Song>, library: LibraryStore): Boolean {
        val first = songs.firstOrNull() ?: return false
        val isLoose = first.album == "Álbum desconocido" || library.isSingle(first)
        val candidates = ArrayList<String>()
        if (!isLoose) {
            throttle()
            val artist = library.splitArtists(first.albumArtist ?: first.artist).firstOrNull() ?: first.artist
            val results = ITunes.search("$artist ${Match.cleanAlbum(first.album)}", "album")
            candidates += results.filter { Match.album(it.collectionName ?: "", first.album) && Match.artist(it.artistName ?: "", artist) }.mapNotNull { it.artworkUrl100 }
            if (candidates.all { isRejected(it) }) candidates += results.filter { Match.album(it.collectionName ?: "", first.album) }.mapNotNull { it.artworkUrl100 }
        }
        if (candidates.all { isRejected(it) }) {
            throttle()
            val artist = library.splitArtists(first.artist).firstOrNull() ?: first.artist
            candidates += ITunes.search("$artist ${first.title}", "song")
                .filter { Match.title(it.trackName ?: "", first.title) && Match.artist(it.artistName ?: "", artist) }
                .mapNotNull { it.artworkUrl100 }
        }
        val pick = candidates.firstOrNull { !isRejected(it) } ?: return false
        val data = downloadArtwork(pick) ?: return false
        val saved = songs.filter { saveArtwork(data, it.id, pick) }.map { it.id }
        library.reload(saved)
        return saved.isNotEmpty()
    }
}

// MARK: - Cliente de la API de búsqueda de iTunes

object ITunes {
    @Serializable
    data class Item(
        val collectionId: Long? = null,
        val collectionName: String? = null,
        val artistName: String? = null,
        val trackName: String? = null,
        val releaseDate: String? = null,
        val primaryGenreName: String? = null,
        val artworkUrl100: String? = null,
    ) {
        val year: Int? get() = releaseDate?.take(4)?.toIntOrNull()
    }

    @Serializable
    data class Track(
        val wrapperType: String? = null,
        val trackName: String? = null,
        val trackNumber: Int? = null,
        val discNumber: Int? = null,
        val discCount: Int? = null,
    )

    @Serializable private data class ItemResponse(val results: List<Item> = emptyList())
    @Serializable private data class TrackResponse(val results: List<Track> = emptyList())

    suspend fun search(term: String, entity: String): List<Item> {
        val body = get("https://itunes.apple.com/search?term=${Net.enc(term)}&entity=$entity&country=ES&limit=15") ?: return emptyList()
        return runCatching { Store.json.decodeFromString(ItemResponse.serializer(), body).results }.getOrDefault(emptyList())
    }

    suspend fun lookupTracks(collectionID: Long): List<Track> {
        val body = get("https://itunes.apple.com/lookup?id=$collectionID&entity=song&country=ES") ?: return emptyList()
        return runCatching { Store.json.decodeFromString(TrackResponse.serializer(), body).results }.getOrDefault(emptyList())
            .filter { it.wrapperType == "track" }
    }

    private suspend fun get(url: String, retry: Boolean = true): String? {
        val r = Net.get(url, 20000)
        if ((r.code == 403 || r.code == 429) && retry) {
            // Demasiadas consultas: espera un minuto y prueba otra vez
            delay(60_000)
            return get(url, false)
        }
        return if (r.code == 200) r.body?.toString(Charsets.UTF_8) else null
    }
}

// MARK: - Comparar nombres sin fallar por tildes, mayúsculas o "(Remastered)"

object Match {
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().filter { it.isLetterOrDigit() }

    /** Quita "(Deluxe Edition)", "[Remastered]", " - EP", " - Single"… */
    fun cleanAlbum(s: String): String =
        s.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").replace(Regex("\\s+-\\s+(EP|Single)$", RegexOption.IGNORE_CASE), "").trim()

    fun album(a: String, b: String): Boolean {
        val x = normalize(cleanAlbum(a)); val y = normalize(cleanAlbum(b))
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || (minOf(x.length, y.length) >= 4 && (x.startsWith(y) || y.startsWith(x)))
    }

    fun title(a: String, b: String): Boolean {
        fun clean(s: String) = normalize(
            s.replace(Regex("\\s*[(\\[](feat|ft|with)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+-\\s+.*(remaster|version|edit|mix).*$", RegexOption.IGNORE_CASE), "")
        )
        val x = clean(a); val y = clean(b)
        return x.isNotEmpty() && y.isNotEmpty() && x == y
    }

    fun artist(a: String, b: String): Boolean {
        val x = normalize(a); val y = normalize(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x))
    }
}
