package com.guillem.mymusic.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.guillem.mymusic.t
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/** Color principal de la app (17) */
enum class AccentChoice(val color: Color, private val key: String) {
    rojo(Color(0.98f, 0.18f, 0.33f), "Rojo"),
    coral(Color(1.0f, 0.45f, 0.4f), "Coral"),
    naranja(Color(1.0f, 0.55f, 0.1f), "Naranja"),
    amarillo(Color(1.0f, 0.78f, 0.0f), "Amarillo"),
    lima(Color(0.6f, 0.85f, 0.1f), "Lima"),
    verde(Color(0.2f, 0.78f, 0.4f), "Verde"),
    menta(Color(0.2f, 0.85f, 0.65f), "Menta"),
    turquesa(Color(0.1f, 0.75f, 0.75f), "Turquesa"),
    cian(Color(0.2f, 0.75f, 1.0f), "Cian"),
    azul(Color(0.0f, 0.48f, 1.0f), "Azul"),
    indigo(Color(0.35f, 0.35f, 0.95f), "Índigo"),
    morado(Color(0.62f, 0.36f, 0.96f), "Morado"),
    lavanda(Color(0.72f, 0.6f, 1.0f), "Lavanda"),
    rosa(Color(1.0f, 0.38f, 0.68f), "Rosa"),
    fucsia(Color(0.95f, 0.2f, 0.85f), "Fucsia"),
    marron(Color(0.72f, 0.5f, 0.32f), "Marrón"),
    grafito(Color(0.6f, 0.62f, 0.66f), "Grafito");

    val label: String get() = t(key)
}

/** Qué pasa al tocar la carátula en Sonando */
@Serializable
enum class ArtworkTapAction {
    nothing, lyrics, artwork, playPause;

    val label: String
        get() = when (this) {
            nothing -> t("No hacer nada")
            lyrics -> t("Mostrar la letra")
            artwork -> t("Ver la carátula en grande")
            playPause -> t("Pausar / reanudar")
        }
}

/** Sitios con buscador propio; en cada uno eliges si la barra va arriba o abajo */
enum class SearchPlace {
    albums, albumDetail, artists, queue, songLists, groups, allSongs;

    val label: String
        get() = when (this) {
            albums -> t("Todos los álbumes")
            albumDetail -> t("Dentro de un álbum")
            artists -> t("Artistas")
            queue -> t("Cola")
            songLists -> t("Listas y playlists")
            groups -> t("Géneros y años")
            allSongs -> t("Todas las canciones")
        }

    /** Arriba en las cuadrículas, abajo en las listas de canciones */
    val defaultBottom: Boolean get() = this == queue || this == albumDetail || this == songLists || this == allSongs
}

/** Entradas de Biblioteca › Explorar */
enum class LibraryItem {
    albums, artists, genres, years, singles;

    val label: String
        get() = when (this) {
            albums -> t("Álbumes")
            artists -> t("Artistas")
            genres -> t("Géneros")
            years -> t("Por año")
            singles -> t("Singles")
        }

    val tab: AppTab?
        get() = when (this) {
            albums -> AppTab.albums
            artists -> AppTab.artists
            genres -> AppTab.genres
            else -> null
        }
}

@Serializable
enum class LyricsAlign { leading, center, trailing }

/** Preferencias de diseño y gestos (Ajustes › Personalización) */
@Serializable
data class DesignPrefs(
    val tabOrder: List<AppTab> = listOf(AppTab.queue, AppTab.nowPlaying, AppTab.albums, AppTab.artists, AppTab.genres, AppTab.lists, AppTab.search, AppTab.settings),
    val hiddenTabs: List<AppTab> = listOf(AppTab.artists, AppTab.genres),
    val tabBarAtTop: Boolean = false,
    val showTabLabels: Boolean = true,
    val swipeChangesTab: Boolean = true,
    val swipeDownGoesBack: Boolean = true,
    val showMiniPlayer: Boolean = true,
    val tintedPlayer: Boolean = true,
    val albumColumns: Int = 3,
    val largeTitles: Boolean = true,
    val artworkTap: ArtworkTapAction = ArtworkTapAction.lyrics,
    /** Letra: 0 pequeña, 1 normal, 2 grande */
    val lyricsSize: Int = 1,
    val lyricsAlign: LyricsAlign = LyricsAlign.leading,
    val lyricsSerif: Boolean = false,
    /** Barra de búsqueda abajo (true) o arriba (false), por sitio */
    val searchBottom: Map<String, Boolean> = emptyMap(),
    /** Sitios donde no quieres buscador */
    val searchHidden: List<String> = emptyList(),
    /** Casilla de Singles en Álbumes y si va al principio o al final */
    val singlesInAlbums: Boolean = true,
    val singlesAtEnd: Boolean = false,
    /** Apartados que NO salen en Biblioteca › Explorar */
    val libraryHidden: List<String> = emptyList(),
    /** Diseño de toda la interfaz (barra, reproductor, filas, cuadrícula…) */
    val skin: Skin = Skin.original,
    /** Color del fondo de toda la app (null = el normal) */
    val backgroundTint: String? = null,
) {
    val backgroundChoice: AccentChoice? get() = backgroundTint?.let { runCatching { AccentChoice.valueOf(it) }.getOrNull() }

    fun showsInLibrary(item: LibraryItem) = item.name !in libraryHidden

    /** Ni en la barra ni en Biblioteca: no se puede entrar */
    fun isUnreachable(item: LibraryItem): Boolean {
        if (showsInLibrary(item)) return false
        item.tab?.let { return it in hiddenTabs }
        if (item == LibraryItem.singles) return !singlesInAlbums || AppTab.albums in hiddenTabs
        return true
    }

    fun searchShown(place: SearchPlace) = place.name !in searchHidden
    fun searchAtBottom(place: SearchPlace) = searchBottom[place.name] ?: place.defaultBottom

    /** Pestañas que se ven, en orden (Ajustes siempre está) */
    val visibleTabs: List<AppTab>
        get() {
            val order = tabOrder + AppTab.entries.filter { it !in tabOrder }
            return order.filter { it == AppTab.settings || it !in hiddenTabs }
        }
}

class AppSettings(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var prefs by mutableStateOf(
        sp.getString("designPrefs", null)?.let {
            runCatching { Store.json.decodeFromString<DesignPrefs>(it) }.getOrNull()
        } ?: DesignPrefs()
    )
        private set

    var accent by mutableStateOf(
        runCatching { AccentChoice.valueOf(sp.getString("accentChoice", "rojo") ?: "rojo") }.getOrDefault(AccentChoice.rojo)
    )
        private set

    /** Tema: 0 = como el móvil, 1 = claro, 2 = oscuro */
    var themeMode by mutableStateOf(sp.getInt("themeMode", 0))
        private set

    fun chooseTheme(mode: Int) {
        themeMode = mode
        sp.edit().putInt("themeMode", mode).apply()
    }

    /** Qué tipo de artistas sale primero */
    var artistsAlbumFirst by mutableStateOf(sp.getBoolean("artistsAlbumFirst", true))
        private set

    fun update(change: (DesignPrefs) -> DesignPrefs) {
        val p = change(prefs)
        if (p == prefs) return
        prefs = p
        sp.edit().putString("designPrefs", Store.json.encodeToString(p)).apply()
    }

    fun chooseAccent(choice: AccentChoice) {
        accent = choice
        sp.edit().putString("accentChoice", choice.name).apply()
    }

    fun chooseArtistsAlbumFirst(v: Boolean) {
        artistsAlbumFirst = v
        sp.edit().putBoolean("artistsAlbumFirst", v).apply()
    }

    fun setTab(tab: AppTab, visible: Boolean) {
        if (tab == AppTab.settings) return
        update { p -> p.copy(hiddenTabs = p.hiddenTabs.filter { it != tab } + if (visible) emptyList() else listOf(tab)) }
    }

    fun setLibrary(item: LibraryItem, visible: Boolean) {
        update { p -> p.copy(libraryHidden = p.libraryHidden.filter { it != item.name } + if (visible) emptyList() else listOf(item.name)) }
    }

    fun moveTab(from: Int, to: Int) {
        update { p ->
            val order = (p.tabOrder + AppTab.entries.filter { it !in p.tabOrder }).toMutableList()
            if (from !in order.indices || to !in order.indices) return@update p
            val item = order.removeAt(from)
            order.add(to, item)
            p.copy(tabOrder = order)
        }
    }

    fun reset() {
        update { DesignPrefs() }
        chooseAccent(AccentChoice.rojo)
    }

    /** Sonando: el tiempo que queda (o la duración) a la izquierda */
    var timeRightOnLeft by mutableStateOf(sp.getBoolean("timeRightOnLeft", false))
        private set
    fun chooseTimeRightOnLeft(v: Boolean) { timeRightOnLeft = v; sp.edit().putBoolean("timeRightOnLeft", v).apply() }

    /** Al tocar el tiempo: lo que queda ↔ duración total */
    var timeShowsTotal by mutableStateOf(sp.getBoolean("timeShowsTotal", false))
        private set
    fun toggleTimeShowsTotal() { timeShowsTotal = !timeShowsTotal; sp.edit().putBoolean("timeShowsTotal", timeShowsTotal).apply() }

    /** Guardar la letra también dentro del archivo (MP3/M4A) */
    var embedLyrics by mutableStateOf(sp.getBoolean("embedLyrics", true))
        private set
    fun chooseEmbedLyrics(v: Boolean) { embedLyrics = v; sp.edit().putBoolean("embedLyrics", v).apply() }

    /** Orden de la cuadrícula de Álbumes */
    var albumSort by mutableStateOf(runCatching { AlbumSort.valueOf(sp.getString("albumSort", "title") ?: "title") }.getOrDefault(AlbumSort.title))
        private set
    var albumSortAscending by mutableStateOf(sp.getBoolean("albumSortAscending", true))
        private set
    fun chooseAlbumSort(sort: AlbumSort, ascending: Boolean) {
        albumSort = sort; albumSortAscending = ascending
        sp.edit().putString("albumSort", sort.name).putBoolean("albumSortAscending", ascending).apply()
    }

    /** Barra para bajar rápido en Álbumes: a la izquierda o a la derecha */
    var scrollerOnLeft by mutableStateOf(sp.getBoolean("scrollerOnLeft", false))
        private set
    fun chooseScrollerOnLeft(v: Boolean) { scrollerOnLeft = v; sp.edit().putBoolean("scrollerOnLeft", v).apply() }

    /** Pone un diseño entero (Original, Diseño 1…4) */
    fun applySkin(skin: Skin) {
        val (p, mode) = skin.apply(prefs)
        update { p }
        chooseAccent(skin.accent)
        chooseTheme(mode)
    }

    fun applySaved(d: SavedDesign) {
        update { d.prefs }
        chooseAccent(runCatching { AccentChoice.valueOf(d.accent) }.getOrDefault(AccentChoice.rojo))
        chooseTheme(d.themeMode)
        chooseTimeRightOnLeft(d.timeLeft)
    }

    fun snapshot(name: String, id: String? = null) = SavedDesign(
        id = id ?: java.util.UUID.randomUUID().toString(), name = name, prefs = prefs,
        accent = accent.name, timeLeft = timeRightOnLeft, themeMode = themeMode,
    )

    fun isCurrent(d: SavedDesign) = d.prefs == prefs && d.accent == accent.name && d.themeMode == themeMode

    // Ajustes sueltos
    fun getBool(key: String, def: Boolean) = sp.getBoolean(key, def)
    fun putBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()
    fun getFloat(key: String, def: Float) = sp.getFloat(key, def)
    fun putFloat(key: String, v: Float) = sp.edit().putFloat(key, v).apply()
    fun getString(key: String, def: String) = sp.getString(key, def) ?: def
    fun putString(key: String, v: String) = sp.edit().putString(key, v).apply()
}
