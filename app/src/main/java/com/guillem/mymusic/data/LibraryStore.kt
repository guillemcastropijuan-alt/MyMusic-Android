package com.guillem.mymusic.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.guillem.mymusic.App
import com.guillem.mymusic.t
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** Biblioteca: canciones (leídas de la carpeta de música), playlists y favoritas */
class LibraryStore(private val context: Context) {
    private val settings = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** Canciones que se ven (sin las excluidas) */
    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    /** Todas, también las excluidas */
    var allSongs by mutableStateOf<List<Song>>(emptyList())
        private set
    var excluded by mutableStateOf<Set<String>>(emptySet())
        private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Nombres de artista que no se separan (Tyler, The Creator…) */
    var artistExceptions by mutableStateOf<List<String>>(emptyList())
        private set
    /** Canciones sueltas agrupadas con el álbum "Singles": se apartan de Álbumes */
    var hideSingles by mutableStateOf(true)
        private set
    var singlesName by mutableStateOf("Singles")
        private set
    var tagOverrides by mutableStateOf<Map<String, TagOverride>>(emptyMap())
        private set
    /** Cambia cuando cambia alguna imagen (fotos de playlist, carátulas) */
    var coversVersion by mutableIntStateOf(0)
        private set

    var isScanning by mutableStateOf(false)
        private set
    var scanDone by mutableIntStateOf(0)
        private set
    var scanTotal by mutableIntStateOf(0)
        private set

    private var pendingRescan = false
    private var forceNext = false

    // Cachés (se recalculan solo cuando cambian las canciones o las excepciones)
    private var cacheVersion by mutableIntStateOf(0)
    private var albumsCache: Pair<Int, List<Album>>? = null
    private var artistsCache: Pair<Int, List<ArtistEntry>>? = null
    private var albumArtistsCache: Pair<Int, List<ArtistEntry>>? = null

    init {
        allSongs = Store.load<List<Song>>(Paths.libraryFile) ?: emptyList()
        excluded = (Store.load<List<String>>(Paths.excludedFile) ?: emptyList()).toSet()
        songs = allSongs.filter { it.id !in excluded }
        playlists = Store.load<List<Playlist>>(Paths.playlistsFile) ?: emptyList()
        favorites = (Store.load<List<String>>(Paths.favoritesFile) ?: emptyList()).toSet()
        artistExceptions = settings.getString("artistExceptions", null)
            ?.let { runCatching { Store.json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }
            ?: ArtistSplitter.defaultExceptions
        hideSingles = settings.getBoolean("hideSingles", true)
        singlesName = settings.getString("singlesName", "Singles") ?: "Singles"
        tagOverrides = Store.load<Map<String, TagOverride>>(Paths.tagOverridesFile) ?: emptyMap()
    }

    // MARK: - Escaneo

    /** force = volver a leer las etiquetas de todas las canciones */
    suspend fun rescan(force: Boolean = false) {
        if (force) forceNext = true
        if (isScanning) { pendingRescan = true; return }
        isScanning = true
        do {
            pendingRescan = false
            val f = forceNext
            forceNext = false
            performScan(f)
        } while (pendingRescan)
        isScanning = false
        scanDone = 0
        scanTotal = 0
    }

    private suspend fun performScan(force: Boolean) {
        val files = withContext(Dispatchers.IO) { allAudioFiles() }
        val known = allSongs.associateBy { it.id }
        val firstScan = known.isEmpty()
        val now = System.currentTimeMillis() / 1000.0

        val toRead = files.filter { file ->
            val old = known[file.relativePath]
            force || old == null || old.metadataVersion != MetadataReader.VERSION ||
                old.fileSize != file.size || abs(old.modified - file.modified) >= 1
        }
        val current = files.map { it.relativePath }.toSet()
        val result = allSongs.filter { it.id in current }.toMutableList()
        val indexByID = HashMap<String, Int>()
        result.forEachIndexed { i, s -> indexByID[s.id] = i }

        scanTotal = toRead.size
        scanDone = 0
        var count = 0
        for (file in toRead) {
            ArtworkCache.remove(file.relativePath)
            var song = withContext(Dispatchers.IO) { MetadataReader.read(file) }
            tagOverrides[song.id]?.let { song = it.apply(song) }
            val old = known[song.id]
            song = song.copy(addedAt = old?.addedAt ?: old?.modified ?: if (firstScan) file.modified else now)
            val i = indexByID[song.id]
            if (i != null) result[i] = song else {
                indexByID[song.id] = result.size
                result.add(song)
            }
            count++
            if (count % 10 == 0) scanDone = count
            if (count % 100 == 0) publish(result.toList())
        }
        publish(result)
        findCopies()
    }

    private suspend fun publish(list: List<Song>) {
        val sorted = withContext(Dispatchers.Default) { list.sortedWith { a, b -> Text.compare(a.title, b.title) } }
        if (sorted != allSongs) {
            allSongs = sorted
            applyExclusion()
            saveLibrary()
        }
    }

    // MARK: - Carpetas del móvil

    /** Carpetas donde hay música en el móvil (con cuántas canciones), incluidas las ocultas */
    var deviceFolders by mutableStateOf<List<Pair<String, Int>>>(emptyList())
        private set
    private var hiddenFolders by mutableStateOf(settings.getStringSet("hiddenFolders", emptySet())?.toSet() ?: emptySet())
    private var shownFolders by mutableStateOf(settings.getStringSet("shownFolders", emptySet())?.toSet() ?: emptySet())

    /** Notas de voz, grabaciones y llamadas no salen si no las activas */
    private fun hiddenByDefault(folder: String): Boolean {
        val f = folder.lowercase()
        return listOf("whatsapp", "voice notes", "voice recorder", "recordings", "call", "telegram audio", "notifications", "ringtones", "alarms").any { f.contains(it) }
    }

    fun isFolderHidden(folder: String) = folder in hiddenFolders || (folder !in shownFolders && hiddenByDefault(folder))

    fun setFolderHidden(folder: String, hide: Boolean) {
        hiddenFolders = if (hide) hiddenFolders + folder else hiddenFolders - folder
        shownFolders = if (hide) shownFolders - folder else shownFolders + folder
        settings.edit().putStringSet("hiddenFolders", hiddenFolders).putStringSet("shownFolders", shownFolders).apply()
    }

    private fun allAudioFiles(): List<Paths.AudioFile> {
        val device = Paths.scanDevice(context)
        deviceFolders = device.groupingBy { java.io.File(it.relativePath).parent ?: "/" }.eachCount()
            .toList().sortedWith { x, y -> Text.compare(x.first, y.first) }
        return Paths.scanAudioFiles() + device.filter { !isFolderHidden(java.io.File(it.relativePath).parent ?: "/") }
    }

    // MARK: - Copias hechas por versiones anteriores (al importar se copiaban)

    /** Copias dentro de la app de canciones que ya están en el móvil: copia -> original */
    var copies by mutableStateOf<List<Pair<Song, Song>>>(emptyList())
        private set

    val copiesBytes: Long get() = copies.sumOf { it.first.fileSize }

    private fun findCopies() {
        val originals = allSongs.filter { it.isOnDevice }.groupBy { it.file.name.lowercase() + "|" + it.fileSize }
        copies = allSongs.filter { !it.isOnDevice }.mapNotNull { c ->
            originals[c.file.name.lowercase() + "|" + c.fileSize]?.firstOrNull()?.let { c to it }
        }
    }

    /**
     * Borra las copias y pasa todo lo suyo (playlists, favoritas, escuchas, letras,
     * carátulas, etiquetas corregidas, colas) a la canción original del móvil.
     */
    suspend fun removeCopies(): Long {
        val list = copies
        if (list.isEmpty()) return 0
        val map = list.associate { it.first.id to it.second.id }
        var freed = 0L
        withContext(Dispatchers.IO) {
            for ((copy, original) in list) {
                fun move(from: File, to: File) { if (from.exists() && !to.exists()) from.renameTo(to) else from.delete() }
                move(LyricsStore.customFile(copy.id), LyricsStore.customFile(original.id))
                move(LyricsStore.ignoreFile(copy.id), LyricsStore.ignoreFile(original.id))
                move(Paths.customArtworkFile(copy.id), Paths.customArtworkFile(original.id))
                move(Paths.deletedArtworkMarker(copy.id), Paths.deletedArtworkMarker(original.id))
                move(Paths.onlineArtworkFile(copy.id), Paths.onlineArtworkFile(original.id))
                move(Paths.onlineArtworkSource(copy.id), Paths.onlineArtworkSource(original.id))
                // La letra .lrc que venía con la copia se guarda como letra de la canción
                val lrc = copy.lrcFile
                if (lrc.exists()) {
                    if (!LyricsStore.hasCustom(original.id)) runCatching { LyricsStore.saveCustom(lrc.readText(), original.id) }
                    lrc.delete()
                }
                Paths.artworkFile(copy.id).delete()
                if (copy.file.delete()) freed += copy.fileSize
            }
            // Carpetas que se quedan vacías
            Paths.music.walkBottomUp().filter { it.isDirectory && it != Paths.music && (it.list()?.isEmpty() == true) }.forEach { it.delete() }
        }
        tagOverrides = tagOverrides.entries.associate { (k, v) -> (map[k] ?: k) to v }
        Store.save(Paths.tagOverridesFile, tagOverrides)
        favorites = favorites.map { map[it] ?: it }.toSet()
        playlists = playlists.map { p -> p.copy(songIDs = p.songIDs.map { map[it] ?: it }.distinct()) }
        excluded = excluded.map { map[it] ?: it }.toSet()
        Store.save(Paths.excludedFile, excluded.toList())
        saveFavorites(); savePlaylists()
        App.stats.renameIDs(map)
        App.player.renameIDs(map, allSongs)
        allSongs = allSongs.filter { it.id !in map.keys }
        applyExclusion()
        saveLibrary()
        copies = emptyList()
        reload(map.values.toList())
        return freed
    }

    /** Solo para canciones de la carpeta de la app: las del móvil se ocultan, no se borran */
    fun delete(song: Song) {
        if (song.isOnDevice) { setExcluded(listOf(song.id), true); return }
        song.file.delete()
        Paths.artworkFile(song.id).delete()
        ArtworkCache.remove(song.id)
        allSongs = allSongs.filter { it.id != song.id }
        applyExclusion()
        playlists = playlists.map { p -> p.copy(songIDs = p.songIDs.filter { it != song.id }) }
        favorites = favorites - song.id
        saveLibrary(); savePlaylists(); saveFavorites()
    }

    // MARK: - Favoritas

    fun isFavorite(song: Song) = song.id in favorites

    fun toggleFavorite(song: Song) {
        favorites = if (song.id in favorites) favorites - song.id else favorites + song.id
        saveFavorites()
    }

    val favoriteSongs: List<Song> get() = songs.filter { it.id in favorites }

    // MARK: - Editor de etiquetas

    /** Cambia campos en varias canciones. Un valor vacío vuelve a lo que pone el archivo. */
    suspend fun updateTags(changes: Map<TagField, String>, ids: List<String>) {
        if (changes.isEmpty()) return
        val map = tagOverrides.toMutableMap()
        for (id in ids) {
            val values = (map[id]?.values ?: emptyMap()).toMutableMap()
            for ((field, raw) in changes) {
                val v = raw.trim()
                if (v.isEmpty()) values.remove(field.name) else values[field.name] = v
            }
            if (values.isEmpty()) map.remove(id) else map[id] = TagOverride(values)
        }
        tagOverrides = map
        Store.save(Paths.tagOverridesFile, map)
        reload(ids)
    }

    /** Datos encontrados en internet: solo rellena los campos que faltan */
    suspend fun fillMissing(perSong: Map<String, Map<TagField, String>>, extra: Set<String> = emptySet()) {
        val touched = extra.toMutableSet()
        val map = tagOverrides.toMutableMap()
        for ((id, fields) in perSong) {
            val values = (map[id]?.values ?: emptyMap()).toMutableMap()
            for ((field, value) in fields) if (field.name !in values && value.isNotEmpty()) values[field.name] = value
            if (values.isEmpty()) map.remove(id) else map[id] = TagOverride(values)
            touched.add(id)
        }
        if (touched.isEmpty()) return
        tagOverrides = map
        Store.save(Paths.tagOverridesFile, map)
        reload(touched.toList())
    }

    fun hasTagEdits(song: Song) = tagOverrides.containsKey(song.id)

    /** Vuelve a leer esas canciones del archivo y aplica las correcciones */
    suspend fun reload(ids: List<String>) {
        val list = allSongs.toMutableList()
        val positions = HashMap<String, Int>()
        list.forEachIndexed { i, s -> positions[s.id] = i }
        for (id in ids) {
            val i = positions[id] ?: continue
            val old = list[i]
            var fresh = withContext(Dispatchers.IO) {
                MetadataReader.read(Paths.AudioFile(id, old.fileSize, old.modified))
            }
            ArtworkCache.remove(id)
            fresh = fresh.copy(addedAt = old.addedAt)
            tagOverrides[id]?.let { fresh = it.apply(fresh) }
            list[i] = fresh
        }
        coversVersion++
        publish(list)
    }

    /** Cambiar la carátula de una o varias canciones por una foto */
    suspend fun setCustomArtwork(data: ByteArray, ids: List<String>) {
        withContext(Dispatchers.IO) {
            for (id in ids) {
                MetadataReader.saveSquare(data, Paths.customArtworkFile(id), 600)
                Paths.deletedArtworkMarker(id).delete()
            }
        }
        reload(ids)
    }

    /**
     * Borrar la carátula (la que sea: tuya, del archivo o de internet). La de internet queda
     * apuntada para que al volver a buscar no salga la misma.
     */
    suspend fun deleteArtwork(ids: List<String>) {
        withContext(Dispatchers.IO) {
            for (id in ids) {
                val src = Paths.onlineArtworkSource(id)
                if (src.exists()) OnlineFiller.reject(src.readText())
                Paths.onlineArtworkFile(id).delete()
                src.delete()
                Paths.customArtworkFile(id).delete()
                Paths.deletedArtworkMarker(id).writeText("")
            }
        }
        reload(ids)
    }

    /** Volver a la carátula del archivo */
    suspend fun removeCustomArtwork(ids: List<String>) {
        for (id in ids) {
            Paths.customArtworkFile(id).delete()
            Paths.deletedArtworkMarker(id).delete()
        }
        reload(ids)
    }

    fun hasCustomArtwork(ids: List<String>) = ids.any { Paths.customArtworkFile(it).exists() }

    // MARK: - Listas inteligentes

    var smartLists by mutableStateOf(Store.load<List<SmartList>>(Paths.smartListsFile) ?: emptyList())
        private set

    fun saveSmartList(list: SmartList) {
        smartLists = if (smartLists.any { it.id == list.id }) smartLists.map { if (it.id == list.id) list else it } else smartLists + list
        Store.save(Paths.smartListsFile, smartLists)
    }

    fun deleteSmartList(id: String) {
        smartLists = smartLists.filter { it.id != id }
        Store.save(Paths.smartListsFile, smartLists)
    }

    // MARK: - Singles

    fun changeHideSingles(v: Boolean) {
        hideSingles = v
        settings.edit().putBoolean("hideSingles", v).apply()
        cacheVersion++
    }

    fun changeSinglesName(name: String) {
        singlesName = name.trim().ifEmpty { "Singles" }
        settings.edit().putString("singlesName", singlesName).apply()
        cacheVersion++
    }

    fun isSingle(song: Song) = song.album.equals(singlesName, ignoreCase = true)

    val singles: List<Song> get() = songs.filter { isSingle(it) }

    private fun withoutSingles(albums: List<Album>): List<Album> =
        if (!hideSingles) albums else albums.filter { !it.name.equals(singlesName, ignoreCase = true) }

    // MARK: - Excepciones de artistas

    fun updateArtistExceptions(list: List<String>) {
        artistExceptions = list
        settings.edit().putString("artistExceptions", Store.json.encodeToString(
            ListSerializer(String.serializer()), list)).apply()
        cacheVersion++
    }

    fun splitArtists(raw: String): List<String> = ArtistSplitter.split(raw, artistExceptions)

    // MARK: - Consultas

    fun search(text: String): List<Song> {
        val q = text.trim()
        if (q.isEmpty()) return songs
        return songs.filter { Text.contains(it.title, q) || Text.contains(it.artist, q) || Text.contains(it.album, q) }
    }

    val recentlyAdded: List<Song>
        get() {
            val list = songs
            recentCache?.let { if (it.first === list) return it.second }
            val v = list.sortedByDescending { it.added }.take(200)
            recentCache = list to v
            return v
        }

    val albums: List<Album>
        get() {
            val v = cacheVersion
            albumsCache?.let { if (it.first == v) return it.second }
            val value = withoutSingles(buildAlbums(songs))
            albumsCache = v to value
            return value
        }

    fun album(id: String): Album? = albums.firstOrNull { it.id == id }
        ?: buildAlbums(songs.filter { it.albumKey == id }).firstOrNull()

    private fun buildAlbums(list: List<Song>): List<Album> =
        list.groupBy { it.albumKey }.map { (key, albumSongs) ->
            val sorted = albumSongs.sortedWith { a, b -> a.compareInAlbum(b) }
            val artistName = albumSongs.firstOrNull { it.albumArtist != null }?.albumArtist
                ?: albumSongs.map { it.artist }.toSet().let { if (it.size == 1) it.first() else "Varios artistas" }
            Album(key, albumSongs.first().album, artistName, sorted)
        }.sortedWith { a, b -> Text.compare(a.name, b.name) }

    /** Artistas individuales. albumArtists = usar el artista de álbum (o el de la canción si no hay) */
    fun artists(albumArtists: Boolean): List<ArtistEntry> {
        val v = cacheVersion
        if (albumArtists) albumArtistsCache?.let { if (it.first == v) return it.second }
        else artistsCache?.let { if (it.first == v) return it.second }

        val names = HashMap<String, String>()
        val byKey = LinkedHashMap<String, MutableList<Song>>()
        for (song in songs) {
            val raw = if (albumArtists) song.albumArtist ?: song.artist else song.artist
            for (name in splitArtists(raw)) {
                val key = name.lowercase()
                names.getOrPut(key) { name }
                byKey.getOrPut(key) { ArrayList() }.add(song)
            }
        }
        val value = byKey.map { (key, list) ->
            ArtistEntry(key, names[key] ?: key, list.sortedForBrowsing(), withoutSingles(buildAlbums(list)))
        }
            // En "Artistas de álbum" solo quien tiene algún álbum (no solo singles)
            .filter { !albumArtists || it.albums.isNotEmpty() }
            .sortedWith { a, b -> Text.compare(a.name, b.name) }
        if (albumArtists) albumArtistsCache = v to value else artistsCache = v to value
        return value
    }

    fun groups(kind: GroupKind): List<SongGroup> {
        val v = cacheVersion
        groupsCache[kind]?.let { if (it.first == v) return it.second }
        val value = buildGroups(kind)
        groupsCache[kind] = v to value
        return value
    }

    private fun buildGroups(kind: GroupKind): List<SongGroup> = when (kind) {
        GroupKind.GENRE -> {
            val names = HashMap<String, String>()
            val byKey = HashMap<String, MutableList<Song>>()
            val none = t("Sin género")
            for (song in songs) {
                val genres = song.genre?.let(ArtistSplitter::splitGenres) ?: emptyList()
                for (g in genres.ifEmpty { listOf(none) }) {
                    val key = g.lowercase()
                    names.getOrPut(key) { g }
                    byKey.getOrPut(key) { ArrayList() }.add(song)
                }
            }
            byKey.map { SongGroup(it.key, names[it.key] ?: it.key, it.value.sortedForBrowsing()) }
                .sortedWith { a, b ->
                    when {
                        a.title == none -> 1
                        b.title == none -> -1
                        else -> Text.compare(a.title, b.title)
                    }
                }
        }
        GroupKind.YEAR -> songs.groupBy { it.year ?: 0 }
            .map { (y, list) -> SongGroup("$y", if (y == 0) t("Sin año") else "$y", list.sortedForBrowsing()) }
            .sortedWith { a, b ->
                val ya = a.id.toInt(); val yb = b.id.toInt()
                when { ya == 0 -> 1; yb == 0 -> -1; else -> yb.compareTo(ya) }
            }
    }

    private var byIDCache: Pair<List<Song>, Map<String, Song>>? = null

    /** Canciones por id (se calcula una vez por cada cambio de la biblioteca) */
    private val byID: Map<String, Song>
        get() {
            val list = songs
            byIDCache?.let { if (it.first === list) return it.second }
            val m = list.associateBy { it.id }
            byIDCache = list to m
            return m
        }

    fun songsIn(playlist: Playlist): List<Song> {
        val m = byID
        return playlist.songIDs.mapNotNull { m[it] }
    }

    fun songsWithIDs(ids: List<String>): List<Song> {
        val m = byID
        return ids.mapNotNull { m[it] }
    }

    private val groupsCache = HashMap<GroupKind, Pair<Int, List<SongGroup>>>()
    private var recentCache: Pair<List<Song>, List<Song>>? = null

    // MARK: - Playlists

    fun createPlaylist(name: String): Playlist {
        val p = Playlist(name = name.trim().ifEmpty { t("Nueva playlist") })
        playlists = playlists + p
        savePlaylists()
        return p
    }

    fun renamePlaylist(id: String, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        playlists = playlists.map { if (it.id == id) it.copy(name = n) else it }
        savePlaylists()
    }

    fun deletePlaylist(id: String) {
        Paths.playlistCover(id).delete()
        playlists = playlists.filter { it.id != id }
        savePlaylists()
    }

    fun setPlaylistCover(data: ByteArray, id: String) {
        MetadataReader.saveSquare(data, Paths.playlistCover(id), 600)
        ArtworkCache.remove("playlist:$id")
        coversVersion++
    }

    fun removePlaylistCover(id: String) {
        Paths.playlistCover(id).delete()
        ArtworkCache.remove("playlist:$id")
        coversVersion++
    }

    fun add(songIDs: List<String>, playlistID: String) {
        playlists = playlists.map { p ->
            if (p.id != playlistID) p else applySort(p.copy(songIDs = p.songIDs + songIDs.filter { it !in p.songIDs }.distinct()))
        }
        savePlaylists()
    }

    /** Ordena una playlist y se queda recordado (null = orden manual) */
    fun sortPlaylist(id: String, sort: SongSort?, ascending: Boolean) {
        playlists = playlists.map { p ->
            if (p.id != id) p else if (sort == null) p.copy(sort = null)
            else applySort(p.copy(sort = sort.name + ":" + if (ascending) "asc" else "desc"))
        }
        savePlaylists()
    }

    /** Coloca las canciones según el orden guardado de la playlist */
    private fun applySort(p: Playlist): Playlist {
        val raw = p.sort ?: return p
        val sort = runCatching { SongSort.valueOf(raw.substringBefore(':')) }.getOrNull() ?: return p
        val asc = raw.substringAfter(':', "asc") != "desc"
        val m = byID
        val known = p.songIDs.mapNotNull { m[it] }
        val unknown = p.songIDs.filter { it !in m }
        val needsStats = sort == SongSort.plays || sort == SongSort.lastPlayed
        val sorted = sort.sorted(known, asc,
            if (needsStats) App.stats.playCounts() else emptyMap(),
            if (needsStats) App.stats.lastPlayedDates() else emptyMap())
        return p.copy(songIDs = sorted.map { it.id } + unknown)
    }

    /** Cambia el orden de las playlists en Biblioteca */
    fun movePlaylist(from: Int, to: Int) {
        val list = playlists.toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        playlists = list
        savePlaylists()
    }

    fun remove(songIDs: List<String>, playlistID: String) {
        playlists = playlists.map { p -> if (p.id != playlistID) p else p.copy(songIDs = p.songIDs.filter { it !in songIDs }) }
        savePlaylists()
    }

    fun setSongs(list: List<Song>, playlistID: String) {
        playlists = playlists.map { p -> if (p.id != playlistID) p else p.copy(songIDs = list.map { it.id }, sort = null) }
        savePlaylists()
    }

    // MARK: - Excluir

    private fun applyExclusion() {
        songs = allSongs.filter { it.id !in excluded }
        cacheVersion++
    }

    fun isExcluded(song: Song) = song.id in excluded

    /** Ocultar canciones de toda la app (no se borran del móvil) */
    fun setExcluded(ids: List<String>, hide: Boolean) {
        excluded = if (hide) excluded + ids else excluded - ids.toSet()
        Store.save(Paths.excludedFile, excluded.toList())
        applyExclusion()
    }

    val excludedSongs: List<Song> get() = allSongs.filter { it.id in excluded }

    // MARK: - Guardado

    private fun saveLibrary() = Store.save(Paths.libraryFile, allSongs)
    private fun savePlaylists() = Store.save(Paths.playlistsFile, playlists)
    private fun saveFavorites() = Store.save(Paths.favoritesFile, favorites.toList())
}
