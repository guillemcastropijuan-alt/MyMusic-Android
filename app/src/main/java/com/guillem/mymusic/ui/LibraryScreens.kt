package com.guillem.mymusic.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.GroupKind
import com.guillem.mymusic.data.LibraryItem
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.SongSort
import com.guillem.mymusic.data.Text as TextUtil
import com.guillem.mymusic.t
import com.guillem.mymusic.tf

/** Biblioteca: explorar, listas automáticas y tus playlists */
@Composable
fun LibraryScreen() {
    val library = App.library
    val stats = App.stats
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    val gap = LocalMiniGap.current
    var showNew by remember { mutableStateOf(false) }
    var deleteID by remember { mutableStateOf<String?>(null) }
    var newSmart by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    val importM3U = rememberM3UImporter()

    when (LocalSkin.current) {
        com.guillem.mymusic.data.Skin.spotify -> { SpotifyLibrary(); return }
        com.guillem.mymusic.data.Skin.appleMusic -> { AppleLibrary(); return }
        com.guillem.mymusic.data.Skin.vinyl -> { VinylLibrary(); return }
        else -> {}
    }

    ScreenFrame(t("Biblioteca"), true) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
            item {
                Group(t("Explorar")) {
                    val rows = buildList<Triple<String, Pair<ImageVector, Color>, () -> Unit>> {
                        if (prefs.showsInLibrary(LibraryItem.albums)) add(Triple(t("Álbumes"), Icons.Rounded.LibraryMusic to Color(0xFFFF9500)) { router.push(tab, Screen.Albums) })
                        if (prefs.showsInLibrary(LibraryItem.artists)) add(Triple(t("Artistas"), Icons.Rounded.Mic to Color(0xFFFF2D55)) { router.push(tab, Screen.Artists) })
                        if (prefs.showsInLibrary(LibraryItem.genres)) add(Triple(t("Géneros"), Icons.Rounded.Piano to Color(0xFF00C7BE)) { router.push(tab, Screen.GroupList(GroupKind.GENRE)) })
                        if (prefs.showsInLibrary(LibraryItem.years)) add(Triple(t("Por año"), Icons.Rounded.CalendarMonth to Color(0xFF34C759)) { router.push(tab, Screen.GroupList(GroupKind.YEAR)) })
                        if (library.hideSingles && prefs.showsInLibrary(LibraryItem.singles)) add(Triple(library.singlesName, Icons.Rounded.MusicNote to Color(0xFF30B0C7)) { router.push(tab, Screen.SongList(SongListKind.singles)) })
                    }
                    rows.forEachIndexed { i, (title, ic, action) ->
                        if (i > 0) RowDivider(58.dp)
                        SettingRow(title, ic.first, ic.second, onClick = action)
                    }
                }
            }
            item {
                Group(t("Canciones")) {
                    SettingRow(t("Todas las canciones"), Icons.AutoMirrored.Rounded.QueueMusic, Color(0xFFFF3B30), onClick = { router.push(tab, Screen.AllSongs) })
                    RowDivider(58.dp)
                    SettingRow(t("Favoritas"), Icons.Rounded.Favorite, Color(0xFFFF3B30), onClick = { router.push(tab, Screen.SongList(SongListKind.favorites)) })
                    RowDivider(58.dp)
                    SettingRow(t("Agregadas recientemente"), Icons.Rounded.AddCircle, Color(0xFF007AFF), onClick = { router.push(tab, Screen.SongList(SongListKind.recentlyAdded)) })
                    RowDivider(58.dp)
                    SettingRow(t("Reproducidas recientemente"), Icons.Rounded.History, Color(0xFFFF9500), onClick = { router.push(tab, Screen.SongList(SongListKind.recentlyPlayed)) })
                    RowDivider(58.dp)
                    SettingRow(t("Más reproducidas"), Icons.Rounded.LocalFireDepartment, Color(0xFFAF52DE), onClick = { router.push(tab, Screen.Stats) })
                    RowDivider(58.dp)
                    SettingRow(t("No reproducidas"), Icons.Rounded.MusicOff, Color(0xFF8E8E93), onClick = { router.push(tab, Screen.SongList(SongListKind.notPlayed)) })
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 20.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Tus listas").uppercase(), fontSize = 13.sp, color = palette.secondary, modifier = Modifier.weight(1f))
                    if (library.playlists.size > 1) Text(
                        if (reordering) t("Hecho") else t("Ordenar"), color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { reordering = !reordering }
                    )
                }
                Column(Modifier.padding(horizontal = 16.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(palette.card)) {
                    if (reordering) {
                        DragColumn(library.playlists.map { it.id }, onMove = { f, to -> library.movePlaylist(f, to) }) { id, handle ->
                            val p = library.playlists.firstOrNull { it.id == id }
                            if (p != null) Row(Modifier.fillMaxWidth().background(palette.card).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                PlaylistCover(p, 48.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(p.name, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = palette.primary, modifier = Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.Rounded.DragHandle, null, tint = palette.secondary, modifier = Modifier.size(44.dp).padding(10.dp).then(handle))
                            }
                        }
                    } else {
                        library.playlists.forEachIndexed { i, p ->
                            if (i > 0) RowDivider(78.dp)
                            PlaylistRow(p.id, onOpen = { router.push(tab, Screen.PlaylistDetail(p.id)) }, onDelete = { deleteID = p.id })
                        }
                        if (library.playlists.isNotEmpty()) RowDivider()
                        SettingRow(t("Nueva lista"), titleColor = accent, onClick = { showNew = true })
                        RowDivider()
                        SettingRow(t("Importar playlists (.m3u)"), titleColor = accent, onClick = importM3U)
                    }
                }
            }
            item {
                Group(t("Listas inteligentes")) {
                    library.smartLists.forEachIndexed { i, l ->
                        if (i > 0) RowDivider(58.dp)
                        SettingRow(l.name, Icons.Rounded.AutoAwesome, Color(0xFF5856D6), onClick = { router.push(tab, Screen.SmartListDetail(l.id)) })
                    }
                    if (library.smartLists.isNotEmpty()) RowDivider()
                    SettingRow(t("Nueva lista inteligente"), titleColor = accent, onClick = { newSmart = true })
                }
            }
        }
    }
    if (newSmart) SmartListEditor(com.guillem.mymusic.data.SmartList()) { newSmart = false }
    if (showNew) NewPlaylistSheet(t("Nueva lista"), onDismiss = { showNew = false }) { library.createPlaylist(it) }
    deleteID?.let { id ->
        ConfirmDialog(t("Borrar lista") + "?", t("Borrar lista"), { deleteID = null }) { library.deletePlaylist(id) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRow(id: String, onOpen: () -> Unit, onDelete: () -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    val p = library.playlists.firstOrNull { it.id == id } ?: return
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = { menu = true }).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlaylistCover(p, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = palette.primary)
                Text(tf("%lld canciones", library.songsIn(p).size), fontSize = 12.sp, color = palette.secondary)
            }
        }
        DropdownMenu(menu, { menu = false }) {
            MenuItem(t("Borrar lista"), Icons.Rounded.Delete, destructive = true) { menu = false; onDelete() }
        }
    }
}

/** Lista sencilla de canciones (favoritas, recientes, un género…) */
@Composable
fun SongListScreen(title: String, songs: List<Song>, emptyText: String = t("No hay canciones."), allowDelete: Boolean = false) {
    val player = App.player
    var query by rememberSaveable { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<Song?>(null) }
    val shown = if (query.isEmpty()) songs else songs.filter {
        TextUtil.contains(it.title, query) || TextUtil.contains(it.artist, query) || TextUtil.contains(it.album, query)
    }
    ScreenFrame(title, false, if (allowDelete) SearchPlace.allSongs else SearchPlace.songLists, query, { query = it },
        if (allowDelete) t("Canciones, artistas o álbumes") else t("Buscar en esta lista"),
        actions = { if (allowDelete) ImportButton() }
    ) { bottom ->
        if (songs.isEmpty()) {
            if (allowDelete) NoMusicState() else EmptyState(title, emptyText)
            return@ScreenFrame
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            if (query.isEmpty()) item(key = "buttons") { PlayShuffleButtons(songs, title, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            items(shown.size, key = { shown[it].id }) { i ->
                SongRow(shown[i], { player.play(shown, i, title) }, onDelete = if (allowDelete && !shown[i].isOnDevice) ({ toDelete = shown[i] }) else null)
            }
        }
    }
    toDelete?.let { s ->
        ConfirmDialog(t("¿Borrar esta canción del móvil?"), tf("Borrar «%@»", s.title), { toDelete = null }) {
            App.library.delete(s)
        }
    }
}

@Composable
fun AllSongsScreen() = SongListScreen(t("Todas las canciones"), App.library.songs, allowDelete = true)

@Composable
fun SongListKindScreen(kind: SongListKind) {
    val library = App.library
    val stats = App.stats
    when (kind) {
        SongListKind.singles -> SongListScreen(library.singlesName, library.singles, tf("No hay canciones con el álbum «%@».", library.singlesName))
        SongListKind.favorites -> SongListScreen(t("Favoritas"), library.favoriteSongs, t("Toca el ❤️ en el reproductor para añadir canciones aquí."))
        SongListKind.recentlyAdded -> SongListScreen(t("Agregadas recientemente"), library.recentlyAdded)
        SongListKind.recentlyPlayed -> SongListScreen(t("Reproducidas recientemente"), library.songsWithIDs(stats.recentlyPlayedIDs()), t("Aún no has escuchado nada."))
        SongListKind.notPlayed -> {
            val played = stats.playedIDs()
            SongListScreen(t("No reproducidas"), library.songs.filter { it.id !in played })
        }
    }
}

/** Lista de géneros o años */
@Composable
fun GroupListScreen(kind: GroupKind, isRoot: Boolean) {
    val library = App.library
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    val groups = library.groups(kind).filter { query.isEmpty() || TextUtil.contains(it.title, query) }
    ScreenFrame(kind.title, isRoot, SearchPlace.groups, query, { query = it }, if (kind == GroupKind.GENRE) t("Buscar género") else t("Buscar año")) { bottom ->
        if (library.songs.isEmpty()) { NoMusicState(); return@ScreenFrame }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            items(groups, key = { it.id }) { g ->
                Row(
                    Modifier.fillMaxWidth().clickable { router.push(tab, Screen.GroupSongs(kind, g.id)) }.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(g.coverSong, Modifier.size(44.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, color = palette.primary)
                        Text(if (g.songs.size == 1) t("1 canción") else tf("%lld canciones", g.songs.size), fontSize = 14.sp, color = palette.secondary)
                    }
                }
            }
        }
    }
}

@Composable
fun GroupSongsScreen(kind: GroupKind, id: String) {
    val g = App.library.groups(kind).firstOrNull { it.id == id }
    SongListScreen(g?.title ?: "", g?.songs ?: emptyList())
}

// MARK: - Playlist

@Composable
fun PlaylistScreen(id: String) {
    val library = App.library
    val player = App.player
    val stats = App.stats
    val palette = LocalPalette.current
    val context = LocalContext.current
    val playlist = library.playlists.firstOrNull { it.id == id }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var sortPick by remember { mutableStateOf<SongSort?>(null) }
    var moreMenu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) library.setPlaylistCover(bytes, id)
        }
    }
    if (playlist == null) {
        ScreenFrame(t("Playlist borrada"), false) { EmptyState(t("Playlist borrada")) }
        return
    }
    // Se calcula solo cuando cambia la lista o la búsqueda (no a cada canción que pasa)
    val allSongs = library.songs
    val songs = remember(playlist, allSongs) { library.songsIn(playlist) }
    val shown = remember(songs, query) { if (query.isEmpty()) songs else songs.filter { TextUtil.contains(it.title, query) || TextUtil.contains(it.artist, query) } }
    val listState = rememberLazyListState()
    val reorder = remember(id) { ReorderState(listState) { from, to ->
        val list = App.library.playlists.firstOrNull { it.id == id }?.let { App.library.songsIn(it) }?.toMutableList() ?: return@ReorderState
        val f = list.indexOfFirst { it.id == from }
        val tt = list.indexOfFirst { it.id == to }
        if (f >= 0 && tt >= 0) { list.add(tt, list.removeAt(f)); App.library.setSongs(list, id) }
    } }

    ScreenFrame(playlist.name, false, SearchPlace.songLists, query, { query = it }, t("Buscar en esta lista"), actions = {
        if (songs.isNotEmpty()) {
            if (editing) TextButton(onClick = { editing = false }) { Text(t("Hecho"), color = accent, fontWeight = FontWeight.SemiBold) }
            else Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, t("Ordenar"), tint = accent) }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    MenuItem(t("Manualmente"), Icons.Rounded.DragHandle) { sortMenu = false; editing = true; query = "" }
                    HorizontalDivider()
                    for (s in SongSort.entries) MenuItem(s.label) { sortMenu = false; sortPick = s }
                }
                DropdownMenu(sortPick != null, { sortPick = null }) {
                    val s = sortPick
                    if (s != null) {
                        MenuItem(s.ascendingLabel) { sortPick = null; library.sortPlaylist(id, s, true) }
                        MenuItem(s.descendingLabel) { sortPick = null; library.sortPlaylist(id, s, false) }
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreHoriz, null, tint = accent) }
            DropdownMenu(moreMenu, { moreMenu = false }) {
                MenuItem(t("Añadir canciones"), Icons.Rounded.Add) { moreMenu = false; picker = true }
                MenuItem(t("Cambiar nombre"), Icons.Rounded.Edit) { moreMenu = false; rename = true }
                MenuItem(t("Cambiar foto"), Icons.Rounded.Photo) {
                    moreMenu = false
                    photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (com.guillem.mymusic.data.Paths.playlistCover(id).exists()) MenuItem(t("Quitar foto"), Icons.Rounded.HideImage, destructive = true) {
                    moreMenu = false; library.removePlaylistCover(id)
                }
            }
        }
    }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = bottom)) {
            item(key = "header") {
                val skin = LocalSkin.current
                val spot = skin == com.guillem.mymusic.data.Skin.spotify
                val vinyl = skin == com.guillem.mymusic.data.Skin.vinyl
                val coverSize = if (spot) 240.dp else if (skin == com.guillem.mymusic.data.Skin.musicolet) 150.dp else 200.dp
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = if (spot) Alignment.Start else Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        val shape = if (vinyl) androidx.compose.foundation.shape.CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(if (spot) 4.dp else 16.dp)
                        Box(Modifier.shadow(16.dp, shape).clip(shape), contentAlignment = Alignment.Center) {
                            PlaylistCover(playlist, coverSize)
                            if (vinyl) Box(Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(palette.background))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(playlist.name, fontSize = if (spot || vinyl) 28.sp else 22.sp, fontWeight = if (spot || vinyl) FontWeight.Black else FontWeight.Bold, textAlign = if (spot) TextAlign.Start else TextAlign.Center, color = palette.primary)
                    Text(
                        tf("%lld canciones", songs.size) + " · " + tf("%lld min", (songs.sumOf { it.duration } / 60).toInt()),
                        fontSize = 13.sp, color = palette.secondary
                    )
                    Spacer(Modifier.height(10.dp))
                    if (songs.isEmpty()) AccentPill(t("Añadir canciones"), Icons.Rounded.Add) { picker = true }
                    else PlayShuffleButtons(songs, playlist.name)
                    Spacer(Modifier.height(8.dp))
                }
            }
            items(shown.size, key = { shown[it].id }, contentType = { "reorder" }) { i ->
                val s = shown[i]
                Box(reorder.itemModifier(s.id)) {
                    SongRow(
                        s, { if (!editing) player.play(shown, i, playlist.name) },
                        showMenu = !editing,
                        trailing = if (editing) ({
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { library.remove(listOf(s.id), id) }) {
                                    Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFF3B30))
                                }
                                Icon(Icons.Rounded.DragHandle, null, tint = palette.secondary, modifier = Modifier.size(44.dp).padding(10.dp).then(reorder.handle(s.id)))
                            }
                        }) else null
                    )
                }
            }
        }
    }
    if (rename) TextInputDialog(t("Cambiar nombre"), playlist.name, onDismiss = { rename = false }) { library.renamePlaylist(id, it) }
    if (picker) SongPickerSheet(t("Añadir canciones"), t("Añadir"), playlistID = id, onDismiss = { picker = false }) {}
}
