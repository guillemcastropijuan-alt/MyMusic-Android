package com.guillem.mymusic.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.platform.LocalContext
import com.guillem.mymusic.data.Paths
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Album
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.Text as TextUtil
import com.guillem.mymusic.data.mmss
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch

/** Pedir permiso para leer la música del móvil (no se copia nada: se lee donde está) */
@Composable
fun rememberMusicAccess(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) rescanDevice()
    }
    return {
        if (Paths.hasAudioPermission(context)) rescanDevice() else launcher.launch(Paths.audioPermission())
    }
}

fun rescanDevice() {
    App.scope.launch {
        App.library.rescan()
        App.player.updateLibrary(App.library.songs)
    }
}

/** Botón ↻: vuelve a buscar música en el móvil */
@Composable
fun ImportButton() {
    val access = rememberMusicAccess()
    IconButton(onClick = access) { Icon(Icons.Rounded.Refresh, t("Buscar música en el móvil"), tint = accent) }
}

@Composable
fun NoMusicState() {
    val context = LocalContext.current
    val access = rememberMusicAccess()
    if (!Paths.hasAudioPermission(context)) EmptyState(
        t("Aún no hay música"),
        t("La app lee la música que ya tienes en el móvil, sin copiarla ni ocupar espacio extra. Necesita permiso para verla."),
        action = t("Permitir acceso a la música") to access
    ) else EmptyState(
        t("Aún no hay música"),
        t("No he encontrado canciones en el móvil. Descárgalas o pásalas desde el ordenador a cualquier carpeta (por ejemplo, Música o Descargas)."),
        action = t("Buscar otra vez") to access
    )
}

@Composable
fun AlbumsScreen(isRoot: Boolean) {
    val library = App.library
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    var query by rememberSaveable { mutableStateOf("") }

    val albums = library.albums.filter { query.isEmpty() || TextUtil.contains(it.name, query) || TextUtil.contains(it.artist, query) }
    val singles = library.singles
    val showSingles = library.hideSingles && prefs.singlesInAlbums && singles.isNotEmpty() &&
        (query.isEmpty() || TextUtil.contains(library.singlesName, query))

    ScreenFrame(
        t("Álbumes"), isRoot, SearchPlace.albums, query, { query = it }, t("Buscar álbum"),
        actions = { ImportButton() }
    ) { bottom ->
        when {
            library.songs.isEmpty() -> NoMusicState()
            albums.isEmpty() && !showSingles -> EmptyState(tf("No hay resultados para «%@»", query))
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(prefs.albumColumns.coerceIn(2, 4)),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = bottom),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showSingles && !prefs.singlesAtEnd) item(key = "singles") { SinglesTile(singles.size) { router.push(tab, Screen.SongList(SongListKind.singles)) } }
                items(albums, key = { it.id }) { album ->
                    AlbumCell(album) { router.push(tab, Screen.AlbumDetail(album.id)) }
                }
                if (showSingles && prefs.singlesAtEnd) item(key = "singles") { SinglesTile(singles.size) { router.push(tab, Screen.SongList(SongListKind.singles)) } }
            }
        }
    }
}

@Composable
fun SinglesTile(count: Int, onClick: () -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    Column(Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(6.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFF2D55), Color(0xFFFF9500)))),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = Color.White, modifier = Modifier.size(36.dp))
                Text(library.singlesName, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(library.singlesName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, color = palette.primary)
        Text(tf("%lld canciones", count), fontSize = 11.sp, color = palette.secondary, maxLines = 1)
    }
}

@Composable
fun AlbumCell(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Column(modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(10.dp))) {
            Artwork(album.coverSong, Modifier.fillMaxWidth(), 10.dp, level = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(album.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.primary)
        Text(album.artist, fontSize = 11.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Cabecera de color (álbum, artista): el fondo es la carátula en su color, que se funde con el negro */
@Composable
fun ColorHeader(song: Song?, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val raw = artworkColor(song)
    // En oscuro el texto es blanco: fondo oscuro. En claro el texto es negro: fondo claro.
    val top = if (palette.dark) androidx.compose.ui.graphics.lerp(palette.background, raw, 0.75f).darkenTo(0.16f)
    else androidx.compose.ui.graphics.lerp(palette.background, raw, 0.55f).lightenTo(0.5f)
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to top, 0.55f to androidx.compose.ui.graphics.lerp(top, palette.background, 0.5f), 1f to palette.background))
    ) { content() }
}

@Composable
fun AlbumDetailScreen(albumID: String) {
    val library = App.library
    val player = App.player
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    val album = library.album(albumID)

    if (album == null) {
        ScreenFrame(t("Álbum"), false) { EmptyState(t("Álbum no encontrado"), icon = Icons.Rounded.Album) }
        return
    }
    val totalMinutes = (album.songs.sumOf { it.duration } / 60).toInt()
    val genre = album.songs.firstNotNullOfOrNull { it.genre }
    val allArtists = library.artists(true) + library.artists(false)
    val artistEntries = library.splitArtists(album.artist).mapNotNull { name -> allArtists.firstOrNull { it.name.equals(name, true) } }
    val albumArtistIDs = library.artists(true).map { it.id }.toSet()
    fun matches(s: Song) = query.isEmpty() || TextUtil.contains(s.title, query) || TextUtil.contains(s.artist, query)

    var editMenu by remember { mutableStateOf(false) }
    ScreenFrame(album.name, false, SearchPlace.albumDetail, query, { query = it }, t("Buscar en este álbum"), actions = {
        Box {
            IconButton(onClick = { editMenu = true }) { Icon(Icons.Rounded.Edit, t("Editar álbum"), tint = accent) }
            DropdownMenu(editMenu, { editMenu = false }) {
                MenuItem(t("Editar etiquetas"), Icons.Rounded.Sell) { editMenu = false; router.tagEditor = album.songs }
                MenuItem(t("Cambiar carátula del álbum"), Icons.Rounded.Image) { editMenu = false; router.artworkEditor = album.songs }
            }
        }
    }) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            item(key = "header") {
                ColorHeader(album.coverSong) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(top = 16.dp, bottom = 12.dp).size(230.dp).shadow(22.dp, RoundedCornerShape(14.dp))) {
                            Artwork(album.coverSong, Modifier.size(230.dp), 14.dp, level = 2)
                        }
                        Text(album.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = palette.primary)
                        var artistMenu by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier
                                    .clickable(enabled = artistEntries.isNotEmpty()) {
                                        if (artistEntries.size == 1) router.push(tab, Screen.ArtistDetail(artistEntries[0].id, artistEntries[0].id in albumArtistIDs))
                                        else artistMenu = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(album.artist, fontSize = 19.sp, color = palette.primary, textAlign = TextAlign.Center)
                                if (artistEntries.isNotEmpty()) Icon(
                                    if (artistEntries.size > 1) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                                    null, tint = accent
                                )
                            }
                            DropdownMenu(artistMenu, { artistMenu = false }) {
                                for (e in artistEntries) MenuItem(e.name) { artistMenu = false; router.push(tab, Screen.ArtistDetail(e.id, e.id in albumArtistIDs)) }
                            }
                        }
                        Text(
                            listOfNotNull(album.year?.toString(), genre, tf("%lld canciones", album.songs.size), tf("%lld min", totalMinutes)).joinToString(" · "),
                            fontSize = 13.sp, color = palette.secondary, textAlign = TextAlign.Center
                        )
                        PlayShuffleButtons(album.songs, album.name, Modifier.padding(top = 14.dp, bottom = 12.dp))
                    }
                }
            }
            // Si el álbum tiene varios discos, cada uno en su apartado
            val discs = album.songs.map { it.discNumber ?: 1 }.toSortedSet().toList()
            if (discs.size > 1) {
                for (disc in discs) {
                    item(key = "disc$disc") { ListHeader(tf("Disco %lld", disc)) }
                    val rows = album.songs.withIndex().filter { (it.value.discNumber ?: 1) == disc && matches(it.value) }
                    items(rows.size, key = { "d$disc-" + rows[it].value.id }) { i ->
                        TrackRow(album, rows[i].value, rows[i].index)
                    }
                }
            } else {
                val rows = album.songs.withIndex().filter { matches(it.value) }
                items(rows.size, key = { rows[it].value.id }) { i -> TrackRow(album, rows[i].value, rows[i].index) }
            }
        }
    }
}

@Composable
private fun TrackRow(album: Album, song: Song, index: Int) {
    val player = App.player
    val palette = LocalPalette.current
    val isCurrent = player.current?.id == song.id
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { player.play(album.songs, index, album.name) }
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) PlayingIndicator(player.isPlaying, accent)
                else Text(song.trackNumber?.toString() ?: "–", fontSize = 15.sp, color = palette.secondary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCurrent) accent else palette.primary
                )
                if (song.artist != album.artist) Text(song.artist, fontSize = 12.sp, color = palette.secondary, maxLines = 1)
            }
            Text(song.duration.mmss(), fontSize = 15.sp, color = palette.secondary)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp, 44.dp)) {
                    Icon(Icons.Rounded.MoreHoriz, null, tint = palette.secondary)
                }
                SongMenu(song, menu, { menu = false })
            }
        }
        HorizontalDivider(color = palette.separator, thickness = 0.5.dp, modifier = Modifier.padding(start = 54.dp))
    }
}
