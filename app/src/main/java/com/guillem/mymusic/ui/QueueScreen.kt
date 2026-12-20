package com.guillem.mymusic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.Text as TextUtil
import com.guillem.mymusic.data.mmss
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.height

/**
 * Cola: toda la cola, con la canción que suena resaltada.
 * Arrastra ≡ para mover; desliza a la derecha para quitar. Puedes mirar otra cola sin cambiar lo que suena.
 */
@Composable
fun QueueScreen() {
    val player = App.player
    val library = App.library
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var viewedID by rememberSaveable { mutableStateOf<String?>(null) }
    var queueMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val queue = player.queue
    val currentIndex = player.index
    val filtering = query.isNotBlank()
    val viewed = player.queues.firstOrNull { it.id == viewedID && it.id != player.activeQueueID }
    val number = player.activeQueueNumber ?: 1

    // Claves estables aunque una canción salga dos veces
    val keys = remember(queue) {
        val seen = HashMap<String, Int>()
        queue.map { s -> val n = (seen[s.id] ?: 0) + 1; seen[s.id] = n; "${s.id}#$n" }
    }
    val keysNow = rememberUpdatedState(keys)
    val reorder = remember { ReorderState(listState) { from, to ->
        val f = keysNow.value.indexOf(from); val tt = keysNow.value.indexOf(to)
        if (f >= 0 && tt >= 0) player.moveInQueue(f, tt)
    } }

    LaunchedEffect(Unit) {
        if (queue.isNotEmpty()) listState.scrollToItem((currentIndex + 1).coerceAtLeast(0), -300)
    }

    ScreenFrame(t("Cola"), true, SearchPlace.queue, query, { query = it }, t("Buscar en esta cola"), actions = {
        if (queue.isNotEmpty()) Box {
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreHoriz, null, tint = accent) }
            DropdownMenu(moreMenu, { moreMenu = false }) {
                MenuItem(t("Cambiar nombre"), Icons.Rounded.Edit) { moreMenu = false; rename = true }
                MenuItem(t("Cerrar esta cola"), Icons.Rounded.Close, destructive = true) { moreMenu = false; player.stop() }
            }
        }
    }) { bottom ->
        if (queue.isEmpty() && player.queues.isEmpty()) {
            EmptyState(
                t("La cola está vacía"), t("Toca una canción en Álbumes, Artistas o Listas para empezar."),
                Icons.AutoMirrored.Rounded.ViewList, t("Ir a Álbumes") to { router.goTo(AppTab.albums) }
            )
            return@ScreenFrame
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = bottom)) {
            // Selector de colas: la app recuerda las 10 últimas
            item(key = "selector") {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val title = if (viewed != null) "${player.queues.indexOf(viewed) + 1}. ${viewed.name}" else "$number. ${player.activeQueueName}"
                    Row(
                        Modifier.clickable(enabled = player.queues.size > 1) { queueMenu = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.primary)
                        if (player.queues.size > 1) Icon(Icons.Rounded.KeyboardArrowDown, null, tint = palette.primary)
                    }
                    DropdownMenu(queueMenu, { queueMenu = false }) {
                        player.queues.forEachIndexed { i, r ->
                            val active = r.id == player.activeQueueID
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${i + 1}. ${r.name}", fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                                        Text(
                                            if (active) tf("Sonando · %lld canciones", queue.size) else tf("%lld canciones", r.songIDs.size),
                                            fontSize = 12.sp, color = palette.secondary
                                        )
                                    }
                                },
                                onClick = { queueMenu = false; viewedID = if (active) null else r.id }
                            )
                        }
                    }
                }
            }

            if (viewed != null) {
                // Mirando otra cola: se ve sin tocar lo que suena
                val byID = library.allSongs.associateBy { it.id }
                val songs = viewed.songIDs.mapNotNull { byID[it] }
                item(key = "viewedHeader") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tf("%lld canciones", songs.size) + " · " + t("No está sonando"), fontSize = 14.sp, color = palette.secondary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewedID = null }) { Text(t("Volver a la que suena"), color = accent, fontWeight = FontWeight.SemiBold) }
                    }
                }
                items(songs.size, key = { "v$it" }) { i ->
                    QueueRow(songs[i], isCurrent = false, handle = null, onTap = {
                        player.switchToQueue(viewed.id)
                        player.jump(i)
                        viewedID = null
                    }) { close -> MenuItem(t("Información de canción"), Icons.Rounded.Info) { close(); router.songInfo = songs[i] } }
                }
                return@LazyColumn
            }

            val skin = com.guillem.mymusic.App.settings.prefs.skin
            val current = player.current
            if (skin != com.guillem.mymusic.data.Skin.original && skin != com.guillem.mymusic.data.Skin.musicolet && current != null) item(key = "status") {
                // Sonando ahora, en grande (Diseños 1, 2 y 4)
                val green = Color(0xFF1DB954)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(t("Sonando ahora"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = palette.primary)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (skin == com.guillem.mymusic.data.Skin.vinyl) SpinningDisc(current, 60.dp, player.isPlaying)
                        else Artwork(current, Modifier.size(60.dp), if (skin == com.guillem.mymusic.data.Skin.spotify) 3.dp else 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(current.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (skin == com.guillem.mymusic.data.Skin.spotify) green else palette.primary)
                            Text(current.artist, fontSize = 14.sp, color = palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val btn = if (skin == com.guillem.mymusic.data.Skin.spotify) green else accent
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(btn).clickable { player.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) { Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = if (skin == com.guillem.mymusic.data.Skin.spotify) Color.Black else onColor(btn)) }
                        IconButton(onClick = { scope.launch { listState.animateScrollToItem((currentIndex + 2).coerceAtMost(queue.size + 1), -300) } }) {
                            Icon(Icons.Rounded.GpsFixed, null, tint = palette.secondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("A continuación"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = palette.primary, modifier = Modifier.weight(1f))
                        Text("${currentIndex + 1} / ${queue.size} · " + player.remainingTime.mmss(), fontSize = 12.sp, color = palette.secondary)
                    }
                }
            } else item(key = "status") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { player.togglePlayPause() }) {
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = accent, modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${currentIndex + 1} / ${queue.size}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = palette.primary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, null, tint = palette.secondary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(player.remainingTime.mmss(), fontSize = 14.sp, color = palette.secondary)
                        }
                    }
                    IconButton(onClick = { scope.launch { listState.animateScrollToItem((currentIndex + 2).coerceAtMost(queue.size + 1), -300) } }) {
                        Icon(Icons.Rounded.GpsFixed, null, tint = accent)
                    }
                }
            }

            val visible = queue.indices.filter { i ->
                !filtering || TextUtil.contains(queue[i].title, query) || TextUtil.contains(queue[i].artist, query) || TextUtil.contains(queue[i].album, query)
            }
            items(visible.size, key = { keys[visible[it]] }, contentType = { "reorder" }) { n ->
                val position = visible[n]
                val song = queue[position]
                val key = keys[position]
                SwipeToRemove(key, onRemove = { player.removeFromQueue(position) }) {
                    Box(reorder.itemModifier(key)) {
                        QueueRow(
                            song, isCurrent = position == currentIndex,
                            handle = if (filtering) null else reorder.handle(key),
                            onTap = { player.jump(position) }
                        ) { close ->
                            MenuItem(t("Información de canción"), Icons.Rounded.Info) { close(); router.songInfo = song }
                            MenuItem(t("Quitar de esta cola"), Icons.Rounded.RemoveCircleOutline, destructive = true) { close(); player.removeFromQueue(position) }
                            HorizontalDivider()
                            if (position != currentIndex) MenuItem(t("Reproducir después de la actual"), Icons.AutoMirrored.Rounded.PlaylistPlay) { close(); player.playNext(song) }
                            MenuItem(t("Añadir o quitar de playlist"), Icons.AutoMirrored.Rounded.PlaylistAdd) { close(); router.addToPlaylist = listOf(song.id) }
                            if (library.isFavorite(song)) MenuItem(t("Quitar de favoritas"), Icons.Rounded.FavoriteBorder) { close(); library.toggleFavorite(song) }
                            else MenuItem(t("Añadir a favoritas"), Icons.Rounded.Favorite) { close(); library.toggleFavorite(song) }
                            HorizontalDivider()
                            if (position >= currentIndex) MenuItem(t("Parar después de esta canción"), Icons.Rounded.StopCircle) { close(); player.setSleepAfterSongs(position - currentIndex + 1) }
                            MenuItem(t("Ir al álbum"), Icons.Rounded.LibraryMusic) { close(); router.push(tab, Screen.AlbumDetail(song.albumKey)) }
                            MenuItem(t("Ir al artista"), Icons.Rounded.Mic) {
                                close()
                                router.push(tab, Screen.ArtistDetail((library.splitArtists(song.artist).firstOrNull() ?: song.artist).lowercase(), false))
                            }
                        }
                    }
                }
            }
        }
    }
    if (rename) TextInputDialog(t("Nombre de la cola"), player.activeQueueName, onDismiss = { rename = false }) { name ->
        player.activeQueueID?.let { player.renameQueue(it, name) }
    }
}

/**
 * Deslizar a la derecha (de izquierda a derecha) para quitar de la cola.
 * Hacia la izquierda no se queda el gesto: pasa a la barra y cambia de pestaña.
 */
@Composable
private fun SwipeToRemove(key: String, onRemove: () -> Unit, content: @Composable () -> Unit) {
    val remove = rememberUpdatedState(onRemove)
    val offset = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth.toFloat()
        if (offset.value > 0f) Box(
            Modifier.matchParentSize().background(Color(0xFFFF3B30)).padding(start = 24.dp),
            contentAlignment = Alignment.CenterStart
        ) { Icon(Icons.Rounded.RemoveCircleOutline, t("Quitar"), tint = Color.White) }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(key) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var towardsRight = false
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            // Solo se queda el gesto si va hacia la derecha
                            if (over > 0f) { towardsRight = true; change.consume() }
                        }
                        if (start != null && towardsRight) {
                            horizontalDrag(start.id) { change ->
                                val dx = change.positionChange().x
                                change.consume()
                                scope.launch { offset.snapTo((offset.value + dx).coerceAtLeast(0f)) }
                            }
                            scope.launch {
                                if (offset.value > width * 0.35f) {
                                    offset.animateTo(width, tween(160))
                                    remove.value()
                                    offset.snapTo(0f)
                                } else offset.animateTo(0f, spring(dampingRatio = 0.7f))
                            }
                        }
                    }
                }
        ) { content() }
    }
}

/** Fila de la cola: ≡ para arrastrar, carátula, título / artista / álbum, duración y ⋯ */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueRow(song: Song, isCurrent: Boolean, handle: Modifier?, onTap: () -> Unit, menuItems: @Composable (close: () -> Unit) -> Unit) {
    val player = App.player
    val palette = LocalPalette.current
    val brand = accent
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.background)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (isCurrent) Modifier.background(brand.copy(alpha = 0.10f)).border(1.5.dp, brand.copy(alpha = 0.7f), RoundedCornerShape(14.dp)) else Modifier)
            .combinedClickable(onClick = onTap, onLongClick = { menu = true })
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (handle != null) Icon(
            Icons.Rounded.DragHandle, null, tint = if (isCurrent) brand else palette.tertiary,
            modifier = Modifier.size(28.dp, 48.dp).then(handle)
        )
        Box(Modifier.size(56.dp)) {
            Artwork(song, Modifier.size(56.dp))
            if (isCurrent) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                PlayingIndicator(player.isPlaying, Color.White)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(song.title, fontSize = 16.sp, fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal, color = if (isCurrent) brand else palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, fontSize = 14.sp, color = if (isCurrent) brand else palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(song.album, fontSize = 12.sp, color = if (isCurrent) brand.copy(alpha = 0.8f) else palette.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(song.duration.mmss(), fontSize = 12.sp, color = if (isCurrent) brand.copy(alpha = 0.8f) else palette.tertiary)
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp, 44.dp)) { Icon(Icons.Rounded.MoreHoriz, null, tint = palette.secondary) }
            DropdownMenu(menu, { menu = false }) { menuItems { menu = false } }
        }
    }
}
