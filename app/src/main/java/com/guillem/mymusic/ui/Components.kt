package com.guillem.mymusic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.ArtworkCache
import com.guillem.mymusic.data.Paths
import com.guillem.mymusic.data.Playlist
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.mmss
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

fun tabIcon(tab: AppTab): ImageVector = TabIcons.forTab(tab)

val accent: Color @Composable get() = readableAccent(App.settings.accent.color, LocalPalette.current.dark)

// MARK: - Carátulas

@Composable
private fun rememberBitmap(key: String?, sync: Boolean = false, load: () -> android.graphics.Bitmap?): ImageBitmap? {
    val version = App.library.coversVersion
    // Si ya está en memoria sale en el mismo instante que el título. La grande de Sonando,
    // si aún no está, se lee al momento (es una sola) para que nunca vaya por detrás.
    val initial = remember(key, version) {
        key?.let { ArtworkCache.cached(it) ?: if (sync) load() else null }?.asImageBitmap()
    }
    val state = produceState(initialValue = initial, key, version) {
        if (value != null) return@produceState
        value = if (key == null) null else withContext(Dispatchers.IO) { load()?.asImageBitmap() }
    }
    return state.value
}

/** Carátula cuadrada (o degradado con nota si no tiene) */
@Composable
fun Artwork(song: Song?, modifier: Modifier = Modifier, corner: Dp = 8.dp, level: Int = 0) {
    val key = song?.takeIf { it.hasArtwork }?.let { if (level >= 2) it.id else it.id + "#" + level }
    val bmp = rememberBitmap(key, sync = level >= 2) { song?.let { ArtworkCache.sized(it, level) } }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            NotePlaceholder()
        }
    }
}

@Composable
fun NotePlaceholder(colors: List<Color> = listOf(Color(0xFFFF2D55), Color(0xFFAF52DE))) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(maxWidth * 0.45f))
    }
}

/** Foto de una playlist: la que elijas o, si no, un mosaico con sus carátulas */
@Composable
fun PlaylistCover(playlist: Playlist, size: Dp) {
    val library = App.library
    val key = "playlist:${playlist.id}"
    val custom = rememberBitmap(key) { Paths.playlistCover(playlist.id).takeIf { it.exists() }?.let { ArtworkCache.load(key, it) } }
    Box(Modifier.size(size).clip(RoundedCornerShape(maxOf(6.dp, size * 0.08f)))) {
        if (custom != null) {
            Image(custom, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val covers = library.songsIn(playlist).filter { it.hasArtwork }.distinctBy { it.album }.take(4)
            if (covers.size >= 4) {
                Column {
                    Row { Artwork(covers[0], Modifier.size(size / 2), 0.dp); Artwork(covers[1], Modifier.size(size / 2), 0.dp) }
                    Row { Artwork(covers[2], Modifier.size(size / 2), 0.dp); Artwork(covers[3], Modifier.size(size / 2), 0.dp) }
                }
            } else Artwork(covers.firstOrNull(), Modifier.size(size), 0.dp, level = if (size > 100.dp) 1 else 0)
        }
    }
}

// MARK: - Filas

/** Ondas de "sonando ahora" */
@Composable
fun PlayingIndicator(playing: Boolean, tint: Color, size: Dp = 18.dp) {
    Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause, null, tint = tint, modifier = Modifier.size(size))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    showArtwork: Boolean = true,
    showMenu: Boolean = true,
    onDelete: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val player = App.player
    val palette = LocalPalette.current
    val skin = LocalSkin.current
    val isCurrent = player.current?.id == song.id
    var menu by remember { mutableStateOf(false) }
    val compact = skin == com.guillem.mymusic.data.Skin.musicolet
    val artSize = skin.rowArtwork.dp
    val shape = RoundedCornerShape(skin.rowCorner.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = { if (showMenu) menu = true })
            .padding(start = 16.dp, end = if (showMenu) 0.dp else 16.dp, top = if (compact) 4.dp else 6.dp, bottom = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading?.invoke()
        if (showArtwork) {
            Box(Modifier.size(artSize)) {
                Artwork(song, Modifier.size(artSize), skin.rowCorner.dp)
                if (isCurrent) Box(
                    Modifier.fillMaxSize().clip(shape).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) { PlayingIndicator(player.isPlaying, Color.White) }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compact) 15.sp else 16.sp,
                fontWeight = if (isCurrent || skin.rowTitleBold) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isCurrent) accent else palette.primary
            )
            Text(
                if (skin.rowShowsAlbum) "${song.artist} · ${song.album}" else song.artist,
                maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compact) 12.sp else 14.sp, color = palette.secondary
            )
        }
        if (trailing != null) trailing() else if (isCurrent && !showArtwork) PlayingIndicator(player.isPlaying, accent)
        else if (skin.rowTrailing == com.guillem.mymusic.data.Skin.RowTrailing.duration)
            Text(song.duration.mmss(), fontSize = 12.sp, color = palette.tertiary, modifier = Modifier.padding(start = 8.dp))
        if (showMenu) {
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp, 44.dp)) {
                    Icon(Icons.Rounded.MoreHoriz, null, tint = palette.secondary)
                }
                SongMenu(song, menu, { menu = false }, onDelete)
            }
        }
    }
}

/** Opciones de una canción (⋯ o mantener pulsada) */
@Composable
fun SongMenu(song: Song, expanded: Boolean, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, extra: (@Composable (close: () -> Unit) -> Unit)? = null) {
    val library = App.library
    val player = App.player
    val router = LocalRouter.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        extra?.invoke(onDismiss)
        MenuItem(t("Información de canción"), Icons.Rounded.Info) { onDismiss(); router.songInfo = song }
        if (library.isFavorite(song)) MenuItem(t("Quitar de favoritas"), Icons.Rounded.FavoriteBorder) { onDismiss(); library.toggleFavorite(song) }
        else MenuItem(t("Añadir a favoritas"), Icons.Rounded.Favorite) { onDismiss(); library.toggleFavorite(song) }
        MenuItem(t("Reproducir a continuación"), Icons.AutoMirrored.Rounded.PlaylistPlay) { onDismiss(); player.playNext(song) }
        MenuItem(t("Añadir a la cola"), Icons.AutoMirrored.Rounded.QueueMusic) { onDismiss(); player.addToQueue(song) }
        MenuItem(t("Añadir o quitar de playlist"), Icons.AutoMirrored.Rounded.PlaylistAdd) { onDismiss(); router.addToPlaylist = listOf(song.id) }
        MenuItem(t("Editar etiquetas"), Icons.Rounded.Edit) { onDismiss(); router.tagEditor = listOf(song) }
        MenuItem(t("Cambiar carátula"), Icons.Rounded.Image) { onDismiss(); router.artworkEditor = listOf(song) }
        MenuItem(t("Ocultar de la biblioteca"), Icons.Rounded.VisibilityOff) { onDismiss(); library.setExcluded(listOf(song.id), true) }
        if (onDelete != null) MenuItem(t("Borrar del móvil"), Icons.Rounded.Delete, destructive = true) { onDismiss(); onDelete() }
    }
}

@Composable
fun MenuItem(text: String, icon: ImageVector? = null, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) Color(0xFFFF3B30) else LocalPalette.current.primary
    DropdownMenuItem(
        text = { Text(text, color = color) },
        leadingIcon = icon?.let { { Icon(it, null, tint = color) } },
        onClick = onClick
    )
}

/** Botones Reproducir / Aleatorio / ⋯ (cola nueva) */
@Composable
fun PlayShuffleButtons(songs: List<Song>, name: String, modifier: Modifier = Modifier) {
    val player = App.player
    val palette = LocalPalette.current
    val skin = LocalSkin.current
    var menu by remember { mutableStateOf(false) }
    val enabled = songs.isNotEmpty()
    @Composable
    fun newQueueMenu(m: Modifier) {
        Box {
            Box(m.clickable(enabled) { menu = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreHoriz, null, tint = if (skin == com.guillem.mymusic.data.Skin.original) accent else palette.secondary)
            }
            DropdownMenu(menu, { menu = false }) {
                MenuItem(t("Reproducir en una cola nueva"), Icons.Rounded.Add) { menu = false; player.playInNewQueue(songs, name) }
                MenuItem(t("Aleatorio en una cola nueva"), Icons.Rounded.Shuffle) { menu = false; player.playInNewQueue(songs, name, shuffle = true) }
            }
        }
    }
    val alpha = if (enabled) 1f else 0.5f
    when (skin) {
        com.guillem.mymusic.data.Skin.spotify -> Row(modifier.fillMaxWidth().alpha(alpha), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // ⋯ a la izquierda; aleatorio y el gran botón verde a la derecha
            newQueueMenu(Modifier.size(40.dp, 44.dp))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { player.shufflePlay(songs, name) }, enabled = enabled) { Icon(Icons.Rounded.Shuffle, t("Aleatorio"), tint = palette.secondary, modifier = Modifier.size(28.dp)) }
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF1DB954)).clickable(enabled) { player.playInOrder(songs, name) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.PlayArrow, t("Reproducir"), tint = Color.Black, modifier = Modifier.size(32.dp)) }
        }
        com.guillem.mymusic.data.Skin.musicolet -> Row(modifier.fillMaxWidth().alpha(alpha), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Dos botones planos del color elegido
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(accent).clickable(enabled) { player.playInOrder(songs, name) }.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = onColor(accent), modifier = Modifier.size(18.dp))
                Text(" " + t("Reproducir"), color = onColor(accent), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).border(1.5.dp, accent, RoundedCornerShape(4.dp)).clickable(enabled) { player.shufflePlay(songs, name) }.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Shuffle, null, tint = accent, modifier = Modifier.size(18.dp))
                Text(" " + t("Aleatorio"), color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            newQueueMenu(Modifier.size(40.dp, 44.dp))
        }
        com.guillem.mymusic.data.Skin.vinyl -> Row(modifier.fillMaxWidth().alpha(alpha), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
            // Botones redondos
            Box(Modifier.size(54.dp).clip(CircleShape).background(palette.primary.copy(alpha = 0.1f)).clickable(enabled) { player.shufflePlay(songs, name) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shuffle, t("Aleatorio"), tint = palette.primary)
            }
            Box(Modifier.size(74.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(accent).clickable(enabled) { player.playInOrder(songs, name) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, t("Reproducir"), tint = onColor(accent), modifier = Modifier.size(40.dp))
            }
            newQueueMenu(Modifier.size(54.dp).clip(CircleShape).background(palette.primary.copy(alpha = 0.1f)))
        }
        else -> Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(t("Reproducir"), Icons.Rounded.PlayArrow, enabled) { player.playInOrder(songs, name) }
            Pill(t("Aleatorio"), Icons.Rounded.Shuffle, enabled) { player.shufflePlay(songs, name) }
            newQueueMenu(Modifier.size(46.dp, 47.dp).clip(RoundedCornerShape(12.dp)).background(palette.fill))
        }
    }
}

@Composable
private fun RowScope.Pill(title: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .weight(1f)
            .height(47.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.fill)
            .clickable(enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(title, color = accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AccentPill(title: String, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(47.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val on = onColor(accent)
        if (icon != null) { Icon(icon, null, tint = on, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        Text(title, color = on, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

/** Icono en un cuadrado de color (como en Ajustes del iPhone) */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 30.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(color),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = onColor(color), modifier = Modifier.size(size * 0.58f)) }
}

// MARK: - Barra de título y buscador

/** Título de la pantalla: grande a la izquierda en las principales, pequeño y centrado dentro */
@Composable
fun TitleBar(title: String, isRoot: Boolean, actions: @Composable RowScope.() -> Unit = {}) {
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    val large = isRoot && App.settings.prefs.largeTitles
    if (large) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = palette.primary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
    } else {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            if (!isRoot) {
                Row(
                    Modifier.align(Alignment.CenterStart).clickable { router.pop(tab) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Atrás"), tint = accent)
                }
            }
            Text(
                title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp)
            )
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

/**
 * Pantalla con título, buscador (arriba, abajo o ninguno según Personalización) y contenido.
 * El contenido recibe el hueco que tiene que dejar abajo.
 */
@Composable
fun ScreenFrame(
    title: String,
    isRoot: Boolean,
    place: SearchPlace? = null,
    query: String = "",
    onQuery: (String) -> Unit = {},
    prompt: String = "",
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (bottom: Dp) -> Unit,
) {
    val prefs = App.settings.prefs
    val shown = place != null && prefs.searchShown(place)
    val bottom = shown && prefs.searchAtBottom(place!!)
    val gap = LocalMiniGap.current
    Column(Modifier.fillMaxSize().background(LocalPalette.current.background)) {
        TitleBar(title, isRoot, actions)
        if (shown && !bottom) SearchField(query, onQuery, prompt)
        Box(Modifier.weight(1f)) { content(if (bottom) 8.dp else gap + 8.dp) }
        if (bottom) Box(Modifier.padding(bottom = gap)) { SearchField(query, onQuery, prompt, atBottom = true) }
    }
}

/** Buscador fino; al tocarlo se pone a tamaño normal */
@Composable
fun SearchField(query: String, onQuery: (String) -> Unit, prompt: String, atBottom: Boolean = false) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(palette.background)) {
        if (atBottom) HorizontalDivider(color = palette.separator, thickness = 0.5.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (focused) 8.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(if (focused) 12.dp else 9.dp))
                    .background(palette.fill)
                    .padding(horizontal = 10.dp, vertical = if (focused) 9.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = palette.secondary, modifier = Modifier.size(if (focused) 20.dp else 17.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(prompt, color = palette.secondary, fontSize = if (focused) 16.sp else 14.sp, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = palette.primary, fontSize = if (focused) 16.sp else 14.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                    )
                }
                if (query.isNotEmpty()) Icon(
                    Icons.Rounded.Close, null, tint = palette.secondary,
                    modifier = Modifier.size(18.dp).clickable { onQuery("") }
                )
            }
            if (focused) Text(
                t("Cancelar"), color = accent, fontSize = 15.sp,
                modifier = Modifier.padding(start = 10.dp).clickable { onQuery(""); focus.clearFocus() }
            )
        }
        if (!atBottom) HorizontalDivider(color = palette.separator.copy(alpha = 0.3f), thickness = 0.5.dp)
    }
}

/** Mensaje cuando no hay nada que enseñar */
@Composable
fun EmptyState(title: String, message: String? = null, icon: ImageVector = Icons.Rounded.MusicNote, action: Pair<String, () -> Unit>? = null) {
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = palette.secondary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.primary, textAlign = TextAlign.Center)
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            Text(message, fontSize = 15.sp, color = palette.secondary, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            AccentPill(action.first, onClick = action.second)
        }
    }
}

/** Pedir un texto (nombre de playlist, de cola…) */
@Composable
fun TextInputDialog(title: String, initial: String = "", confirm: String = t("Guardar"), placeholder: String = t("Nombre"), onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text(placeholder) }) },
        confirmButton = { TextButton(onClick = { onConfirm(text); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancelar")) } },
    )
}

@Composable
fun ConfirmDialog(title: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = Color(0xFFFF3B30)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancelar")) } },
    )
}

// MARK: - Hojas

/** Añadir o quitar de playlists: cada lista dice si la canción ya está (✓) y se cambia con un toque */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(songIDs: List<String>, onDismiss: () -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    var showNew by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
        val inLists = library.playlists.filter { p -> songIDs.isNotEmpty() && songIDs.all { it in p.songIDs } }
        Text(t("Playlists"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = TextAlign.Center)
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().clickable { showNew = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, null, tint = accent)
                    Spacer(Modifier.width(12.dp))
                    Text(t("Nueva playlist"), color = accent, fontSize = 16.sp)
                }
                Text(
                    if (inLists.isEmpty()) t("No está en ninguna playlist.") else tf("Está en: %@", inLists.joinToString(", ") { it.name }),
                    fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                HorizontalDivider(color = palette.separator, thickness = 0.5.dp)
            }
            items(library.playlists, key = { it.id }) { p ->
                val n = songIDs.count { it in p.songIDs }
                val all = n == songIDs.size && n > 0
                Row(
                    Modifier.fillMaxWidth().clickable { if (all) library.remove(songIDs, p.id) else library.add(songIDs, p.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (all) Icons.Rounded.CheckCircle else if (n > 0) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.RadioButtonUnchecked,
                        null, tint = if (all) accent else palette.tertiary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(p.name, modifier = Modifier.weight(1f), fontSize = 16.sp)
                    Text(if (all) t("Quitar") else t("Añadir"), color = if (all) Color(0xFFFF3B30) else accent, fontSize = 14.sp)
                }
            }
            item {
                Text(t("Toca una lista para añadir o quitar. ✓ = ya está ahí."), fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(16.dp))
            }
        }
    }
    if (showNew) NewPlaylistSheet(onDismiss = { showNew = false }) { name ->
        val p = library.createPlaylist(name)
        library.add(songIDs, p.id)
    }
}

/** Información de canción: etiquetas, archivo y escuchas */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongInfoSheet(song: Song, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song, Modifier.size(72.dp), 10.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(song.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 2)
                        Text(song.artist, color = palette.secondary, fontSize = 15.sp, maxLines = 1)
                    }
                }
            }
            item { SectionHeader(t("Etiquetas")) }
            item { InfoRow(t("Título"), song.title) }
            item { InfoRow(t("Artista"), song.artist) }
            song.albumArtist?.let { item { InfoRow(t("Artista del álbum"), it) } }
            item { InfoRow(t("Álbum"), song.album) }
            song.discNumber?.let { item { InfoRow(t("Disco"), "$it") } }
            song.trackNumber?.let { item { InfoRow(t("Pista"), "$it") } }
            item { InfoRow(t("Año"), song.year?.toString() ?: "—") }
            item { InfoRow(t("Género"), song.genre ?: "—") }
            item { InfoRow(t("Duración"), song.duration.mmss()) }
            item { SectionHeader(t("Archivo")) }
            item { InfoRow(t("Formato"), song.file.extension.uppercase()) }
            item { InfoRow(t("Tamaño"), String.format("%.1f MB", song.fileSize / 1_048_576.0)) }
            if (song.duration > 0) item { InfoRow(t("Calidad aprox."), "${(song.fileSize * 8 / song.duration / 1000).toInt()} kbps") }
            song.addedAt?.let { item { InfoRow(t("Añadida"), DateFormat.getDateInstance(DateFormat.MEDIUM, com.guillem.mymusic.L.locale).format(Date((it * 1000).toLong()))) } }
            item { InfoRow(t("Ruta"), song.id) }
            item { SectionHeader(t("Escuchas")) }
            item { InfoRow(t("Veces escuchada"), "${App.stats.playCount(song.id)}") }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(label, color = palette.primary, fontSize = 15.sp)
        Spacer(Modifier.width(16.dp))
        Text(value, color = palette.secondary, fontSize = 15.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(com.guillem.mymusic.L.locale), fontSize = 13.sp, color = LocalPalette.current.secondary,
        modifier = modifier.padding(start = 32.dp, end = 16.dp, top = 22.dp, bottom = 6.dp)
    )
}

/** Título de apartado dentro de las listas (en negrita) */
@Composable
fun ListHeader(text: String) {
    Text(
        text, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = LocalPalette.current.primary,
        modifier = Modifier.fillMaxWidth().background(LocalPalette.current.background).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
    )
}

// MARK: - Mini reproductor

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val player = App.player
    val song = player.current ?: return
    val palette = LocalPalette.current
    val skin = LocalSkin.current
    val tint = artworkColor(song)
    val library = App.library
    @Composable
    fun titles(m: Modifier, size: Int = 15, bold: Boolean = false, secondary: Color = palette.secondary, titleColor: Color = palette.primary) {
        Column(m) {
            Text(song.title, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, fontSize = size.sp, maxLines = 1, color = titleColor, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
            Text(song.artist, fontSize = 12.sp, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    @Composable
    fun playPause(color: Color = palette.primary) {
        IconButton(onClick = { player.togglePlayPause() }) {
            Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(30.dp), tint = color)
        }
    }
    @Composable
    fun next(color: Color = palette.primary) {
        IconButton(onClick = { player.next() }) { Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(26.dp), tint = color) }
    }
    when (skin.mini) {
        com.guillem.mymusic.data.Skin.MiniStyle.spotify -> {
            // Tarjeta del color de la carátula, "añadir a favoritas" y raya de progreso abajo
            val bg = androidx.compose.ui.graphics.lerp(Color.Black, tint, 0.55f).forWhiteText()
            val fav = library.isFavorite(song)
            Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(8.dp)).background(bg).clickable(onClick = onOpen)) {
                Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song, Modifier.size(40.dp), 4.dp)
                    Spacer(Modifier.width(10.dp))
                    titles(Modifier.weight(1f), 14, true, Color.White.copy(alpha = 0.7f), Color.White)
                    IconButton(onClick = { library.toggleFavorite(song) }) {
                        Icon(if (fav) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline, null, tint = if (fav) Color(0xFF1DB954) else Color.White)
                    }
                    playPause(Color.White)
                }
                MiniProgress(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp), Color.White, track = Color.White.copy(alpha = 0.25f))
            }
        }
        com.guillem.mymusic.data.Skin.MiniStyle.pill -> {
            // Cápsula flotante
            Box(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 8.dp, top = 4.dp).shadow(14.dp, CircleShape).clip(CircleShape).background(palette.card).clickable(onClick = onOpen)) {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song, Modifier.size(38.dp), 19.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(song.title, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, color = palette.primary, modifier = Modifier.weight(1f).basicMarquee(initialDelayMillis = 3000))
                    playPause()
                    next()
                }
            }
        }
        com.guillem.mymusic.data.Skin.MiniStyle.flat -> {
            // Barra plana de lado a lado, con anterior/siguiente
            Box(Modifier.fillMaxWidth().background(palette.card).clickable(onClick = onOpen)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song, Modifier.size(42.dp), 2.dp)
                    Spacer(Modifier.width(10.dp))
                    titles(Modifier.weight(1f))
                    IconButton(onClick = { player.previous() }) { Icon(Icons.Rounded.SkipPrevious, null, tint = palette.primary) }
                    Box(Modifier.size(38.dp).clip(CircleShape).background(accent).clickable { player.togglePlayPause() }, contentAlignment = Alignment.Center) {
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = onColor(accent))
                    }
                    IconButton(onClick = { player.next() }) { Icon(Icons.Rounded.SkipNext, null, tint = palette.primary) }
                }
                MiniProgress(Modifier.align(Alignment.TopStart), accent, track = Color.Transparent, height = 2.dp)
            }
        }
        com.guillem.mymusic.data.Skin.MiniStyle.round -> {
            // Un disco que gira y un anillo de progreso
            Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).shadow(12.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(palette.card).clickable(onClick = onOpen)) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpinningDisc(song, 46.dp, player.isPlaying)
                    Spacer(Modifier.width(12.dp))
                    titles(Modifier.weight(1f), bold = true)
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { player.togglePlayPause() }, contentAlignment = Alignment.Center) {
                        RingProgress(Modifier.fillMaxSize(), accent, palette.primary.copy(alpha = 0.15f))
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = palette.primary, modifier = Modifier.size(22.dp))
                    }
                    next()
                }
            }
        }
        else -> Box(
            Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .background(tint.copy(alpha = 0.28f))
                .clickable(onClick = onOpen)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song, Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                titles(Modifier.weight(1f))
                playPause()
                next()
            }
            MiniProgress(Modifier.align(Alignment.BottomStart), palette.primary)
        }
    }
}

/** Anillo con el progreso de la canción */
@Composable
private fun RingProgress(modifier: Modifier, color: Color, track: Color) {
    val player = App.player
    var progress by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(player.current?.id) {
        while (true) {
            val d = player.duration
            progress = if (d > 0) (player.currentTime / d).toFloat().coerceIn(0f, 1f) else 0f
            kotlinx.coroutines.delay(500)
        }
    }
    androidx.compose.foundation.Canvas(modifier.padding(2.dp)) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = stroke)
        drawArc(color, -90f, 360f * progress, false, style = stroke)
    }
}

@Composable
private fun MiniProgress(modifier: Modifier, color: Color, track: Color? = null, height: Dp = 2.dp) {
    val player = App.player
    val progress = if (player.duration > 0) (player.currentTime / player.duration).toFloat().coerceIn(0f, 1f) else 0f
    if (track != null) {
        Box(modifier.fillMaxWidth().height(height).background(track)) {
            Box(Modifier.fillMaxWidth(progress).height(height).background(color))
        }
    } else Box(
        modifier
            .padding(start = 14.dp, end = 14.dp, bottom = 3.dp)
            .fillMaxWidth(progress)
            .height(height)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.7f))
    )
}

@Composable
fun artworkColor(song: Song?): Color {
    val fallback = Color(0x99FF2D55)
    val known = song?.id?.let { ArtworkCache.cachedColor(it) }
    val state = produceState(initialValue = known ?: fallback, song?.id, song?.hasArtwork, App.library.coversVersion) {
        if (known != null) { value = known; return@produceState }
        value = withContext(Dispatchers.IO) { ArtworkCache.color(song) } ?: fallback
    }
    return state.value
}

@Composable
fun nowPlayingTopColor(): Color {
    val song = App.player.current
    val tint = if (App.settings.prefs.tintedPlayer) artworkColor(song) else Color(0xFF292929)
    return androidx.compose.ui.graphics.lerp(Color.Black, tint, 0.85f).forWhiteText()
}

// MARK: - Ajustes (filas agrupadas)

@Composable
fun Group(header: String? = null, footer: String? = null, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(header) else Spacer(Modifier.height(20.dp))
        Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).background(palette.card)) { content() }
        if (footer != null) Text(footer, fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp))
    }
}

@Composable
fun RowDivider(indent: Dp = 16.dp) {
    HorizontalDivider(color = LocalPalette.current.separator, thickness = 0.5.dp, modifier = Modifier.padding(start = indent))
}

@Composable
fun SettingRow(
    title: String,
    icon: ImageVector? = null,
    color: Color = Color.Gray,
    value: String? = null,
    titleColor: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (icon != null) 9.dp else 12.dp)
            .widthIn(min = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { IconTile(icon, color, 29.dp); Spacer(Modifier.width(12.dp)) }
        Text(title, fontSize = 16.sp, color = titleColor ?: palette.primary, modifier = Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 16.sp, color = palette.secondary, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        trailing?.invoke()
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, icon: ImageVector? = null, color: Color = Color.Gray, onChange: (Boolean) -> Unit) {
    SettingRow(title, icon, color, onClick = { onChange(!checked) }) {
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent),
            modifier = Modifier.height(28.dp)
        )
    }
}

/** Selector de opciones en línea (como los segmentados del iPhone) */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.fill)
            .padding(2.dp)
    ) {
        for ((value, label) in options) {
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) (if (palette.dark) Color(0xFF636366) else Color.White) else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = palette.primary, maxLines = 1)
            }
        }
    }
}

/** Elegir una opción de una lista (abre un menú) */
@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, icon: ImageVector? = null, color: Color = Color.Gray, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingRow(title, icon, color, value = options.firstOrNull { it.first == selected }?.second ?: "", onClick = { open = true })
        DropdownMenu(open, { open = false }, modifier = Modifier.align(Alignment.CenterEnd)) {
            for ((v, label) in options) MenuItem(if (v == selected) "✓  $label" else label) { open = false; onSelect(v) }
        }
    }
}

val ContentBorder = Modifier.border(0.5.dp, Color(0x14FFFFFF), RoundedCornerShape(8.dp))

/** Foto del artista; mientras no hay, la carátula de una de sus canciones */
@Composable
fun ArtistPhoto(name: String, fallback: Song?, size: Dp, shape: androidx.compose.ui.graphics.Shape = CircleShape, modifier: Modifier = Modifier) {
    val store = com.guillem.mymusic.data.ArtistPhotoStore
    val v = store.version
    androidx.compose.runtime.LaunchedEffect(name) { store.request(name) }
    val key = store.cacheKey(name) + "#" + v
    val bmp = rememberBitmap(key) { store.file(name).takeIf { it.exists() }?.let { ArtworkCache.load(store.cacheKey(name), it) } }
    Box(modifier.size(size).clip(shape)) {
        if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Artwork(fallback, Modifier.size(size), 0.dp, level = if (size > 100.dp) 2 else 0)
    }
}
