package com.guillem.mymusic.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush as GBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Album
import com.guillem.mymusic.data.GroupKind
import com.guillem.mymusic.data.LibraryItem
import com.guillem.mymusic.data.SavedDesign
import com.guillem.mymusic.data.SavedDesigns
import com.guillem.mymusic.data.Skin
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.t
import com.guillem.mymusic.tf

// MARK: - Piezas compartidas

/** Carátula como disco de vinilo (redonda, con surcos y agujero) */
@Composable
fun DiscArt(song: Song?, size: Dp, modifier: Modifier = Modifier) {
    val bg = LocalPalette.current.background
    Box(modifier.size(size).clip(CircleShape).background(Color(0xFF141414)), contentAlignment = Alignment.Center) {
        for (i in 0 until 3) Box(
            Modifier.fillMaxSize().padding(size * (0.04f + i * 0.05f)).border(0.6.dp, Color.White.copy(alpha = 0.07f), CircleShape)
        )
        Artwork(song, Modifier.size(size * 0.62f), size, level = if (size > 120.dp) 1 else 0)
        Box(Modifier.size(size * 0.08f).clip(CircleShape).background(bg))
    }
}

/** Disco que gira mientras suena (y se queda quieto en su sitio al parar) */
@Composable
fun SpinningDisc(song: Song?, size: Dp, spinning: Boolean, modifier: Modifier = Modifier) {
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning) {
        if (!spinning) return@LaunchedEffect
        var last = -1L
        while (true) {
            withInfiniteAnimationFrameMillis { now ->
                if (last >= 0) angle = (angle + (now - last) * 0.036f) % 360f
                last = now
            }
        }
    }
    DiscArt(song, size, modifier.graphicsLayer { rotationZ = angle })
}

/** Lo que se puede abrir desde la biblioteca (mismos destinos en todos los diseños) */
private enum class LibDest { albums, artists, genres, years, singles, allSongs, favorites, recentAdded, recentPlayed, mostPlayed }

private fun LibDest.screen(): Screen = when (this) {
    LibDest.albums -> Screen.Albums
    LibDest.artists -> Screen.Artists
    LibDest.genres -> Screen.GroupList(GroupKind.GENRE)
    LibDest.years -> Screen.GroupList(GroupKind.YEAR)
    LibDest.singles -> Screen.SongList(SongListKind.singles)
    LibDest.allSongs -> Screen.AllSongs
    LibDest.favorites -> Screen.SongList(SongListKind.favorites)
    LibDest.recentAdded -> Screen.SongList(SongListKind.recentlyAdded)
    LibDest.recentPlayed -> Screen.SongList(SongListKind.recentlyPlayed)
    LibDest.mostPlayed -> Screen.Stats
}

/** Álbumes con alguna canción añadida hace poco (los más nuevos primero) */
fun recentAlbums(limit: Int): List<Album> {
    val library = App.library
    val keys = LinkedHashSet<String>()
    for (s in library.recentlyAdded) {
        keys.add(s.albumKey)
        if (keys.size >= limit * 2) break
    }
    val byKey = library.albums.associateBy { it.id }
    return keys.mapNotNull { byKey[it] }.take(limit)
}

@Composable
private fun NewListMenu(onNew: () -> Unit, onSmart: () -> Unit, icon: ImageVector = Icons.Rounded.Add) {
    var menu by remember { mutableStateOf(false) }
    val importM3U = rememberM3UImporter()
    Box {
        IconButton(onClick = { menu = true }) { Icon(icon, t("Nueva lista"), tint = accent) }
        DropdownMenu(menu, { menu = false }) {
            MenuItem(t("Nueva lista"), Icons.AutoMirrored.Rounded.QueueMusic) { menu = false; onNew() }
            MenuItem(t("Nueva lista inteligente"), Icons.Rounded.AutoAwesome) { menu = false; onSmart() }
            MenuItem(t("Importar playlists (.m3u)"), Icons.Rounded.FileOpen) { menu = false; importM3U() }
        }
    }
}

@Composable
private fun LibrarySheets(showNew: Boolean, newSmart: Boolean, close: () -> Unit) {
    if (showNew) NewPlaylistSheet(t("Nueva lista"), onDismiss = close) { App.library.createPlaylist(it) }
    if (newSmart) SmartListEditor(com.guillem.mymusic.data.SmartList()) { close() }
}

// MARK: - Diseño 1: "Tu biblioteca" con filtros en chips y una sola lista

@Composable
fun SpotifyLibrary() {
    val library = App.library
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var filter by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var newSmart by remember { mutableStateOf(false) }
    val filters = listOf("playlists" to t("Playlists"), "albums" to t("Álbumes"), "artists" to t("Artistas"))

    ScreenFrame(t("Tu biblioteca"), true, actions = { NewListMenu({ showNew = true }, { newSmart = true }) }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (filter != null) Box(
                        Modifier.size(32.dp).clip(CircleShape).background(palette.fill).clickable { filter = null },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp), tint = palette.primary) }
                    for ((key, name) in filters) {
                        if (filter != null && filter != key) continue
                        val on = filter == key
                        Text(
                            name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) Color.Black else palette.primary,
                            modifier = Modifier.clip(CircleShape).background(if (on) Color(0xFF1DB954) else palette.fill)
                                .clickable { filter = if (on) null else key }.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            if (filter == null || filter == "playlists") {
                item {
                    SpotRow(t("Canciones que te gustan"), "📌 " + t("Playlist") + " · " + tf("%lld canciones", library.favoriteSongs.size), onClick = { router.push(tab, LibDest.favorites.screen()) }) {
                        Box(Modifier.fillMaxSize().background(GBrush.linearGradient(listOf(Color(0xFF452BD9), Color(0xFF8CCCC7)))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Favorite, null, tint = Color.White)
                        }
                    }
                }
                for (p in library.playlists) item(key = "p" + p.id) {
                    SpotRow(p.name, t("Playlist") + " · " + tf("%lld canciones", library.songsIn(p).size), onClick = { router.push(tab, Screen.PlaylistDetail(p.id)) }) {
                        PlaylistCover(p, 60.dp)
                    }
                }
                for (l in library.smartLists) item(key = "s" + l.id) {
                    SpotRow(l.name, t("Lista inteligente"), onClick = { router.push(tab, Screen.SmartListDetail(l.id)) }) {
                        Box(Modifier.fillMaxSize().background(GBrush.verticalGradient(listOf(Color(0xFF5856D6), Color(0xFFAF52DE)))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White)
                        }
                    }
                }
            }
            if ((filter == null || filter == "artists") && prefs.showsInLibrary(LibraryItem.artists)) {
                val artists = library.artists(true).take(if (filter == null) 8 else 500)
                for (a in artists) item(key = "a" + a.id) {
                    SpotRow(a.name, t("Artista"), circle = true, onClick = { router.push(tab, Screen.ArtistDetail(a.id, true)) }) {
                        ArtistPhoto(a.name, a.coverSong, 60.dp)
                    }
                }
            }
            if ((filter == null || filter == "albums") && prefs.showsInLibrary(LibraryItem.albums)) {
                val albums = if (filter == null) recentAlbums(12) else library.albums
                for (al in albums) item(key = "al" + al.id) {
                    SpotRow(al.name, t("Álbum") + " · " + al.artist, onClick = { router.push(tab, Screen.AlbumDetail(al.id)) }) {
                        Artwork(al.coverSong, Modifier.fillMaxSize(), 0.dp)
                    }
                }
            }
            if (filter == null) {
                item { Text(t("Más"), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = palette.primary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)) }
                val more = buildList {
                    add(Triple(LibDest.allSongs, t("Todas las canciones"), Icons.AutoMirrored.Rounded.QueueMusic))
                    add(Triple(LibDest.recentAdded, t("Agregadas recientemente"), Icons.Rounded.AddCircle))
                    add(Triple(LibDest.recentPlayed, t("Reproducidas recientemente"), Icons.Rounded.History))
                    add(Triple(LibDest.mostPlayed, t("Más reproducidas"), Icons.Rounded.LocalFireDepartment))
                    if (prefs.showsInLibrary(LibraryItem.genres)) add(Triple(LibDest.genres, t("Géneros"), Icons.Rounded.Piano))
                    if (prefs.showsInLibrary(LibraryItem.years)) add(Triple(LibDest.years, t("Por año"), Icons.Rounded.CalendarMonth))
                    if (library.hideSingles && prefs.showsInLibrary(LibraryItem.singles)) add(Triple(LibDest.singles, library.singlesName, Icons.Rounded.MusicNote))
                }
                for ((d, title, icon) in more) item(key = "m" + d.name) {
                    SpotRow(title, null, onClick = { router.push(tab, d.screen()) }) {
                        Box(Modifier.fillMaxSize().background(palette.fill), contentAlignment = Alignment.Center) { Icon(icon, null, tint = palette.secondary) }
                    }
                }
            }
        }
    }
    LibrarySheets(showNew, newSmart) { showNew = false; newSmart = false }
}

@Composable
private fun SpotRow(title: String, subtitle: String?, circle: Boolean = false, onClick: () -> Unit, art: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(60.dp).clip(if (circle) CircleShape else RoundedCornerShape(3.dp))) { art() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 14.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// MARK: - Diseño 2: categorías con iconos de color y "Añadido recientemente"

@Composable
fun AppleLibrary() {
    val library = App.library
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var showNew by remember { mutableStateOf(false) }
    var newSmart by remember { mutableStateOf(false) }
    val recent = remember(library.songs) { recentAlbums(12) }

    ScreenFrame(t("Biblioteca"), true, actions = { NewListMenu({ showNew = true }, { newSmart = true }) }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            item {
                Column {
                    @Composable
                    fun cat(d: LibDest, title: String, icon: ImageVector) {
                        Row(
                            Modifier.fillMaxWidth().clickable { router.push(tab, d.screen()) }.padding(horizontal = 20.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, tint = accent, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(title, fontSize = 20.sp, color = palette.primary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.ChevronRight, null, tint = palette.tertiary)
                        }
                        RowDivider(62.dp)
                    }
                    cat(LibDest.favorites, t("Favoritas"), Icons.Rounded.Favorite)
                    if (prefs.showsInLibrary(LibraryItem.artists)) cat(LibDest.artists, t("Artistas"), Icons.Rounded.Mic)
                    if (prefs.showsInLibrary(LibraryItem.albums)) cat(LibDest.albums, t("Álbumes"), Icons.Rounded.LibraryMusic)
                    cat(LibDest.allSongs, t("Canciones"), Icons.Rounded.MusicNote)
                    if (prefs.showsInLibrary(LibraryItem.genres)) cat(LibDest.genres, t("Géneros"), Icons.Rounded.Piano)
                    if (prefs.showsInLibrary(LibraryItem.years)) cat(LibDest.years, t("Por año"), Icons.Rounded.CalendarMonth)
                    if (library.hideSingles && prefs.showsInLibrary(LibraryItem.singles)) cat(LibDest.singles, library.singlesName, Icons.Rounded.MusicNote)
                    cat(LibDest.mostPlayed, t("Más reproducidas"), Icons.Rounded.LocalFireDepartment)
                    cat(LibDest.recentPlayed, t("Reproducidas recientemente"), Icons.Rounded.History)
                }
            }
            if (library.playlists.isNotEmpty() || library.smartLists.isNotEmpty()) {
                item { BigTitle(t("Playlists")) }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (p in library.playlists) Column(Modifier.width(150.dp).clickable { router.push(tab, Screen.PlaylistDetail(p.id)) }) {
                            PlaylistCover(p, 150.dp)
                            Text(p.name, fontSize = 14.sp, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                            Text(tf("%lld canciones", library.songsIn(p).size), fontSize = 12.sp, color = palette.secondary)
                        }
                        for (l in library.smartLists) Column(Modifier.width(150.dp).clickable { router.push(tab, Screen.SmartListDetail(l.id)) }) {
                            Box(Modifier.size(150.dp).clip(RoundedCornerShape(10.dp)).background(GBrush.verticalGradient(listOf(Color(0xFFFF2D55), Color(0xFFFF3B30)))), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                            Text(l.name, fontSize = 14.sp, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                            Text(t("Lista inteligente"), fontSize = 12.sp, color = palette.secondary)
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { BigTitle(t("Añadido recientemente")) }
                val rows = recent.chunked(2)
                for ((i, pair) in rows.withIndex()) item(key = "r$i") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (al in pair) Box(Modifier.weight(1f)) { AlbumCell(al) { router.push(tab, Screen.AlbumDetail(al.id)) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    LibrarySheets(showNew, newSmart) { showNew = false; newSmart = false }
}

@Composable
private fun BigTitle(text: String) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.primary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp))
}

// MARK: - Diseño 4: burbujas de categorías y estanterías de discos

@Composable
fun VinylLibrary() {
    val library = App.library
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var showNew by remember { mutableStateOf(false) }
    var newSmart by remember { mutableStateOf(false) }
    val recent = remember(library.songs) { recentAlbums(12) }

    ScreenFrame(t("Biblioteca"), true, actions = { NewListMenu({ showNew = true }, { newSmart = true }, Icons.Rounded.AddCircle) }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    @Composable
                    fun bubble(d: LibDest, title: String, icon: ImageVector, color: Color) {
                        Column(Modifier.width(76.dp).clickable { router.push(tab, d.screen()) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(64.dp).shadow(6.dp, CircleShape, ambientColor = color, spotColor = color).clip(CircleShape)
                                    .background(GBrush.verticalGradient(listOf(color, color.copy(alpha = 0.6f)))),
                                contentAlignment = Alignment.Center
                            ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
                            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    if (prefs.showsInLibrary(LibraryItem.albums)) bubble(LibDest.albums, t("Álbumes"), Icons.Rounded.LibraryMusic, Color(0xFFFF9500))
                    if (prefs.showsInLibrary(LibraryItem.artists)) bubble(LibDest.artists, t("Artistas"), Icons.Rounded.Mic, Color(0xFFFF2D55))
                    bubble(LibDest.allSongs, t("Canciones"), Icons.Rounded.MusicNote, Color(0xFFFF3B30))
                    bubble(LibDest.favorites, t("Favoritas"), Icons.Rounded.Favorite, Color(0xFFAF52DE))
                    if (prefs.showsInLibrary(LibraryItem.genres)) bubble(LibDest.genres, t("Géneros"), Icons.Rounded.Piano, Color(0xFF00C7BE))
                    if (prefs.showsInLibrary(LibraryItem.years)) bubble(LibDest.years, t("Por año"), Icons.Rounded.CalendarMonth, Color(0xFF34C759))
                    bubble(LibDest.mostPlayed, t("Más reproducidas"), Icons.Rounded.LocalFireDepartment, Color(0xFF5856D6))
                    bubble(LibDest.recentPlayed, t("Reproducidas recientemente"), Icons.Rounded.History, Color(0xFF30B0C7))
                    if (library.hideSingles && prefs.showsInLibrary(LibraryItem.singles)) bubble(LibDest.singles, library.singlesName, Icons.Rounded.MusicNote, Color(0xFF32ADE6))
                }
            }
            if (recent.isNotEmpty()) item {
                Shelf(t("Recién añadidos")) {
                    for (al in recent) Column(Modifier.width(130.dp).clickable { router.push(tab, Screen.AlbumDetail(al.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        DiscArt(al.coverSong, 130.dp, Modifier.shadow(8.dp, CircleShape))
                        Text(al.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        Text(al.artist, fontSize = 11.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item {
                Shelf(t("Tus listas")) {
                    for (p in library.playlists) Column(Modifier.width(120.dp).clickable { router.push(tab, Screen.PlaylistDetail(p.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.clip(CircleShape)) { PlaylistCover(p, 120.dp) }
                        Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                    for (l in library.smartLists) Column(Modifier.width(120.dp).clickable { router.push(tab, Screen.SmartListDetail(l.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(120.dp).clip(CircleShape).background(GBrush.verticalGradient(listOf(Color(0xFFAF52DE), Color(0xFF5856D6)))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                        Text(l.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                    Column(Modifier.width(120.dp).clickable { showNew = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(120.dp).border(BorderStroke(2.dp, palette.secondary), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, null, tint = accent, modifier = Modifier.size(40.dp))
                        }
                        Text(t("Nueva lista"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
    LibrarySheets(showNew, newSmart) { showNew = false; newSmart = false }
}

@Composable
private fun Shelf(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = LocalPalette.current.primary, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) { content() }
    }
}

// MARK: - Buscar: "Explorar todo" por géneros (Diseños 1, 2 y 4)

private val genrePalette = listOf(
    Color(0xFFDB2678), Color(0xFF1F73D9), Color(0xFF8C33D9), Color(0xFFE6731A),
    Color(0xFF1A9973), Color(0xFFBF1A33), Color(0xFF4D4DBF), Color(0xFF8C731A),
)

@Composable
fun BrowseGenresGrid(onOpen: (String) -> Unit) {
    val skin = LocalSkin.current
    val groups = remember(App.library.songs) { App.library.groups(GroupKind.GENRE).sortedByDescending { it.songs.size }.take(16) }
    if (groups.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((row, pair) in groups.chunked(2).withIndex()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((j, g) in pair.withIndex()) {
                    val color = genrePalette[(row * 2 + j) % genrePalette.size]
                    Box(Modifier.weight(1f).clickable { onOpen(g.id) }) {
                        when (skin) {
                            Skin.vinyl -> Row(
                                Modifier.fillMaxWidth().clip(CircleShape).background(color.copy(alpha = 0.2f)).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DiscArt(g.coverSong, 46.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(g.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, color = LocalPalette.current.primary)
                            }
                            Skin.appleMusic -> Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(10.dp))) {
                                Artwork(g.coverSong, Modifier.fillMaxSize(), 0.dp, level = 1)
                                Box(Modifier.fillMaxSize().background(GBrush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.9f)))))
                                Text(g.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
                            }
                            else -> Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(6.dp)).background(color)) {
                                Box(Modifier.align(Alignment.BottomEnd).offset(x = 18.dp, y = 14.dp).rotate(25f).shadow(4.dp)) {
                                    Artwork(g.coverSong, Modifier.size(62.dp), 3.dp)
                                }
                                Text(g.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// MARK: - Personalización: los diseños y tus diseños guardados

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StylePicker() {
    val settings = App.settings
    val palette = LocalPalette.current
    var saved by remember { mutableStateOf(SavedDesigns.load()) }
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedDesign?>(null) }
    var deleting by remember { mutableStateOf<SavedDesign?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    fun store(list: List<SavedDesign>) { saved = list; SavedDesigns.save(list) }

    SectionHeader(t("Diseño"))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (skin in Skin.entries) SkinCard(skin, settings.prefs.skin == skin) { settings.applySkin(skin) }
    }
    Text(
        t("Cambia toda la interfaz: la barra de pestañas, el mini reproductor, la pantalla de Sonando, las listas y la cuadrícula. Luego puedes retocar cada cosa abajo."),
        fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp)
    )

    Group(t("Mis diseños"), t("Guarda cómo lo tienes todo (diseño, colores, pestañas, letra…) para volver a ponerlo de un toque. Mantén pulsado uno para cambiarle el nombre, actualizarlo o borrarlo.")) {
        for (item in saved) {
            Box {
                Row(
                    Modifier.fillMaxWidth().combinedClickable(onClick = { settings.applySaved(item) }, onLongClick = { menuFor = item.id })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val c = runCatching { com.guillem.mymusic.data.AccentChoice.valueOf(item.accent) }.getOrDefault(com.guillem.mymusic.data.AccentChoice.rojo).color
                    Box(Modifier.size(26.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Brush, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontSize = 16.sp, color = palette.primary)
                        Text(item.prefs.skin.label, fontSize = 12.sp, color = palette.secondary)
                    }
                    if (settings.isCurrent(item)) Icon(Icons.Rounded.Check, null, tint = accent)
                }
                DropdownMenu(menuFor == item.id, { menuFor = null }) {
                    MenuItem(t("Guardar aquí el diseño actual"), Icons.Rounded.Save) {
                        menuFor = null
                        store(saved.map { if (it.id == item.id) settings.snapshot(item.name, item.id) else it })
                    }
                    MenuItem(t("Cambiar nombre"), Icons.Rounded.Edit) { menuFor = null; renaming = item }
                    MenuItem(t("Borrar"), Icons.Rounded.Delete, destructive = true) { menuFor = null; deleting = item }
                }
            }
            RowDivider()
        }
        SettingRow(t("Guardar el diseño actual"), titleColor = accent, onClick = { naming = true })
    }

    if (naming) NewPlaylistSheet(t("Guardar diseño"), t("Nombre del diseño"), Icons.Rounded.Brush, t("Guardar"), tf("Mi diseño %lld", saved.size + 1), onDismiss = { naming = false }) { name ->
        val clean = name.trim().ifEmpty { tf("Mi diseño %lld", saved.size + 1) }
        store(saved + settings.snapshot(clean))
    }
    renaming?.let { item ->
        NewPlaylistSheet(t("Cambiar nombre"), t("Nombre del diseño"), Icons.Rounded.Edit, t("Guardar"), item.name, onDismiss = { renaming = null }) { name ->
            val clean = name.trim()
            if (clean.isNotEmpty()) store(saved.map { if (it.id == item.id) it.copy(name = clean) else it })
        }
    }
    deleting?.let { item ->
        ConfirmDialog(tf("¿Borrar «%@»?", item.name), t("Borrar"), { deleting = null }) { store(saved.filter { it.id != item.id }) }
    }
}

/** Miniatura de cada diseño: un esquema de cómo se ve */
@Composable
private fun SkinCard(skin: Skin, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accentC = skin.accent.color
    val dark = skin == Skin.spotify || skin == Skin.musicolet
    val bg = if (dark) Color(0xFF141414) else Color(0xFFF5F5F5)
    val fg = if (dark) Color.White else Color.Black
    Column(Modifier.width(104.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(104.dp, 150.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) accentC else palette.secondary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(7.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (skin == Skin.musicolet) MiniTabs(skin, accentC, fg)
                val cols = if (skin == Skin.spotify || skin == Skin.appleMusic) 2 else 3
                val r = if (skin == Skin.vinyl) 30.dp else if (skin.albumCorner > 6) 4.dp else 1.5.dp
                repeat(2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(cols) { i ->
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(r)).background(if (i == 0) accentC.copy(alpha = 0.6f) else fg.copy(alpha = 0.18f)))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                when (skin.mini) {
                    Skin.MiniStyle.pill -> Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(12.dp).clip(CircleShape).background(fg.copy(alpha = 0.14f)))
                    Skin.MiniStyle.spotify -> Box(Modifier.fillMaxWidth().height(13.dp).clip(RoundedCornerShape(2.dp)).background(accentC.copy(alpha = 0.7f)))
                    Skin.MiniStyle.flat -> Box(Modifier.fillMaxWidth().height(13.dp).background(fg.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterEnd) {
                        Box(Modifier.padding(end = 4.dp).size(9.dp).clip(CircleShape).background(accentC))
                    }
                    Skin.MiniStyle.round -> Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(fg.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.padding(start = 3.dp).size(10.dp).clip(CircleShape).background(fg.copy(alpha = 0.7f)))
                    }
                    Skin.MiniStyle.card -> Box(Modifier.fillMaxWidth().height(13.dp).clip(RoundedCornerShape(4.dp)).background(accentC.copy(alpha = 0.25f)))
                }
                if (skin != Skin.musicolet) MiniTabs(skin, accentC, fg)
            }
        }
        Text(skin.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, modifier = Modifier.padding(top = 8.dp))
        Text(skin.subtitle, fontSize = 11.sp, color = palette.secondary, maxLines = 2, lineHeight = 13.sp)
    }
}

@Composable
private fun MiniTabs(skin: Skin, accentC: Color, fg: Color) {
    when (skin.tabBar) {
        Skin.TabBarStyle.floating -> Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(fg.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(4) { i -> Box(Modifier.size(5.dp).clip(CircleShape).background(if (i == 1) accentC else fg.copy(alpha = 0.4f))) } }
        }
        Skin.TabBarStyle.textUnderline -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Box(Modifier.size(18.dp, 3.dp).clip(RoundedCornerShape(1.dp)).background(if (i == 0) accentC else fg.copy(alpha = 0.35f)))
                    Box(Modifier.size(18.dp, 1.5.dp).background(if (i == 0) accentC else Color.Transparent))
                }
            }
        }
        Skin.TabBarStyle.dots -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(4) { i ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (i == 1) accentC else fg.copy(alpha = 0.4f)))
                    Box(Modifier.size(2.5.dp).clip(CircleShape).background(if (i == 1) accentC else Color.Transparent))
                }
            }
        }
        else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(4) { i ->
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(1.5.dp)).background(if (i == 1) (if (skin.tabBar == Skin.TabBarStyle.spotify) fg else accentC) else fg.copy(alpha = 0.35f)))
            }
        }
    }
}
