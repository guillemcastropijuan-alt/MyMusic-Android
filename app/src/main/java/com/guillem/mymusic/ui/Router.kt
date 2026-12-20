package com.guillem.mymusic.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.GroupKind
import com.guillem.mymusic.data.Song

/** Pantallas que se abren dentro de una pestaña */
sealed interface Screen {
    val key: String

    data class AlbumDetail(val id: String) : Screen { override val key get() = "album:$id" }
    data class ArtistDetail(val id: String, val albumArtists: Boolean) : Screen { override val key get() = "artist:$albumArtists:$id" }
    data class GroupSongs(val kind: GroupKind, val id: String) : Screen { override val key get() = "group:$kind:$id" }
    data class GroupList(val kind: GroupKind) : Screen { override val key get() = "groups:$kind" }
    data class SongList(val kind: SongListKind) : Screen { override val key get() = "songs:$kind" }
    data class PlaylistDetail(val id: String) : Screen { override val key get() = "playlist:$id" }
    data object Albums : Screen { override val key get() = "albums" }
    data object Artists : Screen { override val key get() = "artists" }
    data object AllSongs : Screen { override val key get() = "allSongs" }
    data object Customize : Screen { override val key get() = "customize" }
    data object PlaybackSettings : Screen { override val key get() = "playback" }
    data object LibrarySettings : Screen { override val key get() = "librarySettings" }
    data object ArtistExceptions : Screen { override val key get() = "exceptions" }
    data object Excluded : Screen { override val key get() = "excluded" }
    data object CompleteData : Screen { override val key get() = "complete" }
    data object Stats : Screen { override val key get() = "stats" }
    data object Folders : Screen { override val key get() = "folders" }
    data object Equalizer : Screen { override val key get() = "eq" }
    data object SampleRates : Screen { override val key get() = "rates" }
    data class SampleRateSongs(val rate: Int) : Screen { override val key get() = "rate:$rate" }
    data class SmartListDetail(val id: String) : Screen { override val key get() = "smart:$id" }
    data object Quality : Screen { override val key get() = "quality" }
    data class QualitySongs(val sound: Boolean, val tier: String) : Screen { override val key get() = "quality:$sound:$tier" }
}

enum class SongListKind { singles, favorites, recentlyAdded, recentlyPlayed, notPlayed }

/** Pestaña activa y lo que hay abierto dentro de cada una */
class Router {
    var tab by mutableStateOf(AppTab.albums)
    /** Pestaña a la que hay que ir (la barra de abajo la mueve con animación) */
    var pendingTab by mutableStateOf<AppTab?>(null)
    val stacks: Map<AppTab, SnapshotStateList<Screen>> = AppTab.entries.associateWith { mutableStateListOf() }
    /** Al cambiar, el apartado vuelve arriba del todo */
    var resetToken by mutableIntStateOf(0)

    // Hojas que se abren desde cualquier sitio
    var addToPlaylist by mutableStateOf<List<String>?>(null)
    var songInfo by mutableStateOf<Song?>(null)
    var tagEditor by mutableStateOf<List<Song>?>(null)
    var artworkEditor by mutableStateOf<List<Song>?>(null)

    fun push(tab: AppTab, screen: Screen) {
        val stack = stacks.getValue(tab)
        if (stack.lastOrNull()?.key != screen.key) stack.add(screen)
    }

    /** Vuelve atrás dentro de la pestaña. false si ya estás al principio. */
    fun pop(tab: AppTab): Boolean {
        val stack = stacks.getValue(tab)
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Toca un icono: si ya estás en esa pestaña, vuelve a su pantalla principal */
    fun select(newTab: AppTab) {
        if (newTab == tab) {
            stacks.getValue(newTab).clear()
            resetToken++
        } else pendingTab = newTab
    }

    fun goTo(newTab: AppTab) {
        if (newTab != tab) pendingTab = newTab
    }
}

val LocalRouter = compositionLocalOf { Router() }
/** En qué pestaña está la pantalla */
val LocalTab = compositionLocalOf { AppTab.albums }
/** Hueco que hay que dejar abajo para el mini reproductor */
val LocalMiniGap = compositionLocalOf<Dp> { 0.dp }
