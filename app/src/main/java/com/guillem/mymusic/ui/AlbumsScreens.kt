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
import com.guillem.mymusic.data.AlbumSort
import com.guillem.mymusic.data.Skin
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture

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
    val settings = App.settings
    val prefs = settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }

    val filtered = library.albums.filter { query.isEmpty() || TextUtil.contains(it.name, query) || TextUtil.contains(it.artist, query) }
    val sort = settings.albumSort
    val ascending = settings.albumSortAscending
    val albums = remember(filtered, sort, ascending) {
        if (sort == AlbumSort.title && ascending) filtered
        else sort.sorted(filtered, ascending,
            if (sort == AlbumSort.plays) App.stats.playCounts() else emptyMap(),
            if (sort == AlbumSort.lastPlayed) App.stats.lastPlayedDates() else emptyMap())
    }
    val singles = library.singles
    val showSingles = library.hideSingles && prefs.singlesInAlbums && singles.isNotEmpty() &&
        (query.isEmpty() || TextUtil.contains(library.singlesName, query))
    val grid = rememberLazyGridState()

    ScreenFrame(
        t("Álbumes"), isRoot, SearchPlace.albums, query, { query = it }, t("Buscar álbum"),
        actions = {
            // Ordenar
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, t("Ordenar por"), tint = accent) }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    for (s in AlbumSort.entries) MenuItem(s.label, if (s == sort) Icons.Rounded.Check else null) {
                        // Al cambiar de criterio, su dirección más lógica
                        settings.chooseAlbumSort(s, if (s != sort) s.defaultAscending else ascending)
                        sortMenu = false
                    }
                    HorizontalDivider()
                    MenuItem(if (sort.isText) t("A → Z") else t("De menos a más"), if (ascending) Icons.Rounded.Check else null) { settings.chooseAlbumSort(sort, true); sortMenu = false }
                    MenuItem(if (sort.isText) t("Z → A") else t("De más a menos"), if (!ascending) Icons.Rounded.Check else null) { settings.chooseAlbumSort(sort, false); sortMenu = false }
                }
            }
            ImportButton()
        }
    ) { bottom ->
        when {
            library.songs.isEmpty() -> NoMusicState()
            albums.isEmpty() && !showSingles -> EmptyState(tf("No hay resultados para «%@»", query))
            else -> Box(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(prefs.albumColumns.coerceIn(2, 4)),
                    state = grid,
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
                if (albums.size > 12) FastScroller(grid, settings.scrollerOnLeft, Modifier.padding(bottom = bottom)) { f ->
                    val i = (f * (albums.size - 1)).toInt().coerceIn(0, albums.size - 1)
                    val a = albums[i]
                    when (sort) {
                        AlbumSort.year -> a.year?.toString() ?: "–"
                        AlbumSort.artist -> a.artist.trim().take(1).uppercase().ifEmpty { "#" }
                        AlbumSort.songs -> a.songs.size.toString()
                        else -> a.name.trim().take(1).uppercase().ifEmpty { "#" }
                    }
                }
            }
        }
    }
}

/** Barra lateral para bajar rápido: muestra dónde estás y, al arrastrarla, la letra por la que vas */
@Composable
fun FastScroller(grid: androidx.compose.foundation.lazy.grid.LazyGridState, onLeft: Boolean, modifier: Modifier = Modifier, label: (Float) -> String) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var lastLabel by remember { mutableStateOf("") }
    var dragFraction by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val scrollable = grid.canScrollForward || grid.canScrollBackward
    if (!scrollable) return
    val fraction by remember {
        androidx.compose.runtime.derivedStateOf {
            val info = grid.layoutInfo
            val total = info.totalItemsCount
            val visible = info.visibleItemsInfo.size
            if (total <= visible || total == 0) 0f else (grid.firstVisibleItemIndex.toFloat() / (total - visible).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val f = if (dragging) dragFraction else fraction
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize().padding(vertical = 8.dp)) {
        val trackPx = with(density) { maxHeight.toPx() }
        val thumbPx = with(density) { 44.dp.toPx() }
        val y = (trackPx - thumbPx) * f
        Box(
            Modifier
                .align(if (onLeft) Alignment.TopStart else Alignment.TopEnd)
                .width(28.dp)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    fun move(py: Float) {
                        val ff = ((py - thumbPx / 2) / (trackPx - thumbPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = ff
                        val total = grid.layoutInfo.totalItemsCount
                        scope.launch { grid.scrollToItem((ff * (total - 1)).toInt().coerceAtLeast(0)) }
                        val text = label(ff)
                        if (text != lastLabel) { lastLabel = text; haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        dragging = true
                        move(down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull() ?: break
                            if (!c.pressed) break
                            c.consume()
                            move(c.position.y)
                        }
                        dragging = false
                    }
                }
        ) {
            Box(
                Modifier.align(Alignment.Center).width(if (dragging) 6.dp else 4.dp).fillMaxHeight()
                    .clip(CircleShape).background(LocalPalette.current.secondary.copy(alpha = if (dragging) 0.3f else 0.15f))
            )
            Box(
                Modifier.align(Alignment.TopCenter).offset { androidx.compose.ui.unit.IntOffset(0, y.toInt()) }
                    .width(if (dragging) 10.dp else 6.dp).height(44.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(accent)
            )
        }
        if (dragging) {
            val bubble = with(density) { 62.dp.toPx() }
            Box(
                Modifier
                    .align(if (onLeft) Alignment.TopStart else Alignment.TopEnd)
                    .offset { androidx.compose.ui.unit.IntOffset(with(density) { (if (onLeft) 56.dp else (-56).dp).roundToPx() }, (y + thumbPx / 2 - bubble / 2).coerceIn(0f, trackPx - bubble).toInt()) }
                    .defaultMinSize(62.dp, 62.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalPalette.current.card)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text(lastLabel, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.primary) }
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
    val skin = LocalSkin.current
    val corner = skin.albumCorner.dp
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = if (skin == Skin.vinyl) Alignment.CenterHorizontally else Alignment.Start) {
        if (skin == Skin.vinyl) {
            // Redonda, con el agujero del disco
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape), contentAlignment = Alignment.Center) {
                Artwork(album.coverSong, Modifier.fillMaxWidth(), 0.dp, level = 1)
                Box(Modifier.size(10.dp).clip(CircleShape).background(palette.background))
            }
        } else Box(Modifier.fillMaxWidth().then(if (skin.albumShadow) Modifier.shadow(6.dp, RoundedCornerShape(corner)) else Modifier)) {
            Artwork(album.coverSong, Modifier.fillMaxWidth(), corner, level = 1)
        }
        Spacer(Modifier.height(4.dp))
        when (skin) {
            Skin.spotify -> {
                Text(album.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.primary)
                Text(t("Álbum") + " · " + album.artist, fontSize = 11.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Skin.musicolet -> Text(album.name, fontWeight = FontWeight.Medium, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = palette.primary, lineHeight = 14.sp)
            else -> {
                Text(album.name, fontWeight = if (skin == Skin.appleMusic) FontWeight.Normal else FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.primary)
                Text(album.artist, fontSize = 11.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
                    AlbumHeader(album, artistEntries.map { it.id to it.name }, albumArtistIDs, genre, totalMinutes)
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

/** Cabecera de un álbum, según el diseño */
@Composable
private fun AlbumHeader(album: Album, entries: List<Pair<String, String>>, albumArtistIDs: Set<String>, genre: String?, totalMinutes: Int) {
    val palette = LocalPalette.current
    val skin = LocalSkin.current
    val router = LocalRouter.current
    val tab = LocalTab.current
    var artistMenu by remember { mutableStateOf(false) }
    val meta = listOfNotNull(album.year?.toString(), genre, tf("%lld canciones", album.songs.size), tf("%lld min", totalMinutes)).joinToString(" · ")
    fun openArtist() {
        if (entries.size == 1) router.push(tab, Screen.ArtistDetail(entries[0].first, entries[0].first in albumArtistIDs))
        else if (entries.size > 1) artistMenu = true
    }
    @Composable
    fun artistMenuPopup() {
        DropdownMenu(artistMenu, { artistMenu = false }) {
            for ((id, name) in entries) MenuItem(name) { artistMenu = false; router.push(tab, Screen.ArtistDetail(id, id in albumArtistIDs)) }
        }
    }
    when (skin) {
        Skin.spotify -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(250.dp).shadow(24.dp, RoundedCornerShape(4.dp))) { Artwork(album.coverSong, Modifier.size(250.dp), 4.dp, level = 2) }
            }
            Text(album.name, fontSize = 28.sp, fontWeight = FontWeight.Black, color = palette.primary, lineHeight = 32.sp)
            Box {
                Row(Modifier.padding(vertical = 6.dp).clickable(enabled = entries.isNotEmpty()) { openArtist() }, verticalAlignment = Alignment.CenterVertically) {
                    ArtistPhoto(entries.firstOrNull()?.second ?: album.artist, album.coverSong, 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(album.artist, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.primary)
                }
                artistMenuPopup()
            }
            Text(listOfNotNull(t("Álbum"), album.year?.toString(), tf("%lld min", totalMinutes)).joinToString(" · "), fontSize = 13.sp, color = palette.secondary)
            PlayShuffleButtons(album.songs, album.name, Modifier.padding(top = 6.dp, bottom = 8.dp))
        }
        Skin.musicolet -> Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Artwork(album.coverSong, Modifier.size(124.dp), 2.dp, level = 1)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(album.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.primary, maxLines = 3)
                    Box {
                        Row(Modifier.padding(vertical = 4.dp).clickable(enabled = entries.isNotEmpty()) { openArtist() }, verticalAlignment = Alignment.CenterVertically) {
                            Text(album.artist, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = accent)
                            if (entries.isNotEmpty()) Icon(if (entries.size > 1) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight, null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                        artistMenuPopup()
                    }
                    Text(meta, fontSize = 12.sp, color = palette.secondary)
                }
            }
            PlayShuffleButtons(album.songs, album.name, Modifier.padding(top = 12.dp))
        }
        Skin.vinyl -> Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // El disco asomando de su funda
            Box(Modifier.fillMaxWidth().height(230.dp).padding(top = 14.dp), contentAlignment = Alignment.Center) {
                DiscArt(album.coverSong, 200.dp, Modifier.offset(x = 62.dp))
                Box(Modifier.offset(x = (-40).dp).shadow(14.dp, RoundedCornerShape(6.dp))) { Artwork(album.coverSong, Modifier.size(210.dp), 6.dp, level = 2) }
            }
            Text(album.name, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = palette.primary, lineHeight = 32.sp, modifier = Modifier.padding(top = 10.dp))
            Box {
                Text(
                    album.artist, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = palette.primary.copy(alpha = 0.85f),
                    modifier = Modifier.padding(vertical = 6.dp).clip(CircleShape).background(palette.primary.copy(alpha = 0.15f))
                        .clickable(enabled = entries.isNotEmpty()) { openArtist() }.padding(horizontal = 14.dp, vertical = 5.dp)
                )
                artistMenuPopup()
            }
            Text(meta, fontSize = 13.sp, color = palette.secondary, textAlign = TextAlign.Center)
            PlayShuffleButtons(album.songs, album.name, Modifier.padding(top = 12.dp, bottom = 12.dp))
        }
        else -> Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 16.dp, bottom = 12.dp).size(230.dp).shadow(22.dp, RoundedCornerShape(14.dp))) {
                Artwork(album.coverSong, Modifier.size(230.dp), 14.dp, level = 2)
            }
            Text(album.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = palette.primary)
            Box {
                Row(
                    Modifier.clickable(enabled = entries.isNotEmpty()) { openArtist() }.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(album.artist, fontSize = 19.sp, color = palette.primary, textAlign = TextAlign.Center)
                    if (entries.isNotEmpty()) Icon(
                        if (entries.size > 1) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                        null, tint = accent
                    )
                }
                artistMenuPopup()
            }
            Text(meta, fontSize = 13.sp, color = palette.secondary, textAlign = TextAlign.Center)
            PlayShuffleButtons(album.songs, album.name, Modifier.padding(top = 14.dp, bottom = 12.dp))
        }
    }
}

@Composable
private fun TrackRow(album: Album, song: Song, index: Int) {
    val player = App.player
    val palette = LocalPalette.current
    val skin = LocalSkin.current
    val isCurrent = player.current?.id == song.id
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { player.play(album.songs, index, album.name) }
                .padding(start = 16.dp, top = if (skin == Skin.musicolet) 7.dp else 10.dp, bottom = if (skin == Skin.musicolet) 7.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (skin != Skin.spotify) Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) PlayingIndicator(player.isPlaying, accent)
                else Text(song.trackNumber?.toString() ?: "–", fontSize = 15.sp, color = palette.secondary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCurrent) accent else palette.primary
                )
                if (song.artist != album.artist || skin == Skin.spotify) Text(song.artist, fontSize = 12.sp, color = palette.secondary, maxLines = 1)
            }
            if (skin != Skin.spotify) Text(song.duration.mmss(), fontSize = 15.sp, color = palette.secondary)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp, 44.dp)) {
                    Icon(Icons.Rounded.MoreHoriz, null, tint = palette.secondary)
                }
                SongMenu(song, menu, { menu = false })
            }
        }
        if (skin != Skin.spotify && skin != Skin.vinyl) HorizontalDivider(color = palette.separator, thickness = 0.5.dp, modifier = Modifier.padding(start = 54.dp))
    }
}
