package com.guillem.mymusic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.guillem.mymusic.App
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.ArtworkTapAction
import com.guillem.mymusic.data.mmss
import com.guillem.mymusic.player.RepeatMode
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.ui.text.style.TextOverflow

/** Sonando: carátula, título, barra de tiempo y controles */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen() {
    val player = App.player
    val library = App.library
    val prefs = App.settings.prefs
    val router = LocalRouter.current
    val song = player.current
    if (song == null) {
        Box(Modifier.fillMaxSize().background(LocalPalette.current.background)) {
            EmptyState(
                t("No suena nada"), t("Elige una canción en Álbumes, Artistas o Listas."), Icons.Rounded.MusicNote,
                t("Ir a Álbumes") to { router.goTo(AppTab.albums) }
            )
        }
        return
    }
    // El fondo se oscurece lo justo para que el texto blanco se lea siempre
    val tint = (if (prefs.tintedPlayer) artworkColor(song) else Color(0xFF292929)).forWhiteText()
    val favorite = library.isFavorite(song)
    var bigArtwork by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(App.settings.getBool("showLyrics", false)) }
    fun toggleLyrics() { showLyrics = !showLyrics; App.settings.putBool("showLyrics", showLyrics) }
    val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.86f, spring(dampingRatio = 0.6f), label = "art")
    val white = Color.White
    val skin = LocalSkin.current

    fun artworkTapped() {
        when (prefs.artworkTap) {
            ArtworkTapAction.nothing -> {}
            ArtworkTapAction.lyrics -> toggleLyrics()
            ArtworkTapAction.artwork -> bigArtwork = true
            ArtworkTapAction.playPause -> player.togglePlayPause()
        }
    }

    // La letra, si está abierta; si no, lo que pase el diseño
    @Composable
    fun ColumnScope.artOrLyrics(vertical: androidx.compose.ui.unit.Dp, art: @Composable (side: androidx.compose.ui.unit.Dp) -> Unit) {
        if (showLyrics) Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
            LyricsPanel(song) { toggleLyrics() }
        } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = vertical), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Box(Modifier.pointerInput(prefs.artworkTap) { detectTapGestures { artworkTapped() } }) { art(side) }
        }
    }

    @Composable
    fun moreMenu() {
        Box {
            Box {
                SmallAction(Icons.Rounded.MoreHoriz, false) { menu = true }
                if (player.sleepTimerActive) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(7.dp).clip(CircleShape).background(accent))
            }
            DropdownMenu(menu, { menu = false }) {
                MenuItem(t("Añadir o quitar de playlist"), Icons.AutoMirrored.Rounded.PlaylistAdd) { menu = false; router.addToPlaylist = listOf(song.id) }
                MenuItem(t("Velocidad y tono"), Icons.Rounded.Speed) { menu = false; showSpeed = true }
                MenuItem(t("Editar etiquetas"), Icons.Rounded.Edit) { menu = false; router.tagEditor = listOf(song) }
                MenuItem(t("Cambiar carátula"), Icons.Rounded.Image) { menu = false; router.artworkEditor = listOf(song) }
                MenuItem(if (player.sleepTimerActive) t("Temporizador (activo)") else t("Temporizador"), Icons.Rounded.Bedtime) { menu = false; showSleep = true }
            }
        }
    }

    @Composable
    fun favoriteButton(onIcon: ImageVector = Icons.Rounded.Favorite, offIcon: ImageVector = Icons.Rounded.FavoriteBorder, onColor: Color = App.settings.accent.color.lightenTo(0.12f)) {
        IconButton(onClick = { library.toggleFavorite(song) }) {
            Icon(if (favorite) onIcon else offIcon, null, tint = if (favorite) onColor else white.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
        }
    }

    @Composable
    fun transport(prev: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, play: @Composable () -> Unit) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BigButton(Icons.Rounded.SkipPrevious, prev) { player.previous() }
            Box(Modifier.clip(CircleShape).clickable { player.togglePlayPause() }) { play() }
            BigButton(Icons.Rounded.SkipNext, prev) { player.next() }
        }
    }
    val playIcon = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val repeatIcon = if (player.repeatMode == RepeatMode.one) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat

    val background: Brush = when (skin) {
        // Degradado del color de la carátula a negro, sin difuminar
        com.guillem.mymusic.data.Skin.spotify -> Brush.verticalGradient(listOf(nowPlayingTopColor(), androidx.compose.ui.graphics.lerp(Color.Black, tint, 0.45f), Color(0xFF121212)))
        // Liso y oscuro
        com.guillem.mymusic.data.Skin.musicolet -> androidx.compose.ui.graphics.lerp(Color(0xFF141414), tint, 0.3f).let { Brush.verticalGradient(listOf(it, it)) }
        else -> Brush.verticalGradient(listOf(nowPlayingTopColor(), tint.copy(alpha = 0.75f).compositeOver(Color.Black), Color.Black))
    }

    Box(Modifier.fillMaxSize().background(background)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 8.dp)) {
            when (skin) {
                com.guillem.mymusic.data.Skin.spotify -> {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { router.goTo(AppTab.queue) }) { Icon(Icons.Rounded.KeyboardArrowDown, null, tint = white, modifier = Modifier.size(30.dp)) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(t("REPRODUCIENDO DESDE"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.7f))
                            Text(player.activeQueueName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = white, maxLines = 1)
                        }
                        moreMenu()
                    }
                    artOrLyrics(30.dp) { side -> Box(Modifier.size(side).shadow(16.dp, RoundedCornerShape(8.dp))) { Artwork(song, Modifier.size(side), 8.dp, level = 2) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(song.title, fontSize = 24.sp, fontWeight = FontWeight.Black, color = white, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                            Text(song.artist, fontSize = 17.sp, color = white.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                        }
                        favoriteButton(Icons.Rounded.CheckCircle, Icons.Rounded.AddCircleOutline, Color(0xFF1DB954))
                    }
                    PlayerScrub(Modifier.padding(top = 14.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { player.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, null, tint = if (player.isShuffled) Color(0xFF1DB954) else white) }
                        transport(30.dp, Modifier.weight(1f)) {
                            Box(Modifier.size(68.dp).clip(CircleShape).background(white), contentAlignment = Alignment.Center) { Icon(playIcon, null, tint = Color.Black, modifier = Modifier.size(36.dp)) }
                        }
                        IconButton(onClick = { player.cycleRepeat() }) { Icon(repeatIcon, null, tint = if (player.repeatMode != RepeatMode.off) Color(0xFF1DB954) else white) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallAction(Icons.Rounded.Speed, player.playbackRate != 1f || player.pitchSemitones != 0f) { showSpeed = true }
                        Spacer(Modifier.weight(1f))
                        SmallAction(Icons.Rounded.FormatQuote, showLyrics) { toggleLyrics() }
                        SmallAction(Icons.AutoMirrored.Rounded.QueueMusic, false) { router.goTo(AppTab.queue) }
                    }
                }
                com.guillem.mymusic.data.Skin.musicolet -> {
                    val brand = App.settings.accent.color.lightenTo(0.12f)
                    val upNext = player.queue.getOrNull(player.index + 1)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clickable(remember { MutableInteractionSource() }, null) { router.goTo(AppTab.queue) }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FormatListNumbered, null, tint = brand)
                        Spacer(Modifier.width(10.dp))
                        Text(player.activeQueueName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = white, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(10.dp))
                        Text("${player.index + 1}/${player.queue.size}", fontSize = 12.sp, color = white.copy(alpha = 0.6f))
                        Spacer(Modifier.weight(1f))
                        moreMenu()
                    }
                    artOrLyrics(18.dp) { side -> Artwork(song, Modifier.size(side * 0.94f), 4.dp, level = 2) }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(song.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = white, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                        Text("${song.artist} — ${song.album}", fontSize = 15.sp, color = white.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PlayerScrub(Modifier.padding(top = 12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SmallAction(Icons.Rounded.Shuffle, player.isShuffled) { player.toggleShuffle() }
                        SmallAction(repeatIcon, player.repeatMode != RepeatMode.off) { player.cycleRepeat() }
                        SmallAction(Icons.Rounded.FormatQuote, showLyrics) { toggleLyrics() }
                        favoriteButton()
                        SmallAction(Icons.Rounded.Speed, player.playbackRate != 1f || player.pitchSemitones != 0f) { showSpeed = true }
                    }
                    transport(26.dp, Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                        Box(Modifier.size(72.dp).shadow(10.dp, CircleShape, ambientColor = brand, spotColor = brand).clip(CircleShape).background(brand), contentAlignment = Alignment.Center) {
                            Icon(playIcon, null, tint = onColor(brand), modifier = Modifier.size(36.dp))
                        }
                    }
                    // Lo que suena después
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).clip(RoundedCornerShape(6.dp)).background(white.copy(alpha = 0.07f))
                            .clickable { router.goTo(AppTab.queue) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("SIGUIENTE"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = brand)
                        Spacer(Modifier.width(8.dp))
                        Text(upNext?.let { "${it.title} · ${it.artist}" } ?: "—", fontSize = 12.sp, color = white.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                com.guillem.mymusic.data.Skin.vinyl -> {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallAction(Icons.AutoMirrored.Rounded.QueueMusic, false) { router.goTo(AppTab.queue) }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                player.activeQueueName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = white, maxLines = 1,
                                modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        moreMenu()
                    }
                    artOrLyrics(26.dp) { side -> SpinningDisc(song, side, player.isPlaying, Modifier.shadow(24.dp, CircleShape)) }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(song.title, fontSize = 26.sp, fontWeight = FontWeight.Black, color = white, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                        Text(song.artist, fontSize = 19.sp, color = white.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PlayerScrub(Modifier.padding(top = 16.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallAction(Icons.Rounded.Shuffle, player.isShuffled) { player.toggleShuffle() }
                        transport(28.dp, Modifier.weight(1f)) {
                            Box(Modifier.size(84.dp).clip(CircleShape).background(white.copy(alpha = 0.16f)).border(1.5.dp, white.copy(alpha = 0.35f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(playIcon, null, tint = white, modifier = Modifier.size(42.dp))
                            }
                        }
                        favoriteButton()
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
                        SmallAction(repeatIcon, player.repeatMode != RepeatMode.off) { player.cycleRepeat() }
                        SmallAction(Icons.Rounded.FormatQuote, showLyrics) { toggleLyrics() }
                        SmallAction(Icons.Rounded.Speed, player.playbackRate != 1f || player.pitchSemitones != 0f) { showSpeed = true }
                    }
                }
                else -> {
                    // De dónde viene la música (en el Diseño 2, solo la rayita de arriba)
                    if (skin == com.guillem.mymusic.data.Skin.appleMusic) Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(38.dp, 5.dp).clip(CircleShape).background(white.copy(alpha = 0.35f)).clickable { router.goTo(AppTab.queue) })
                    } else Column(
                        Modifier.fillMaxWidth().padding(top = 10.dp).clickable(remember { MutableInteractionSource() }, null) { router.goTo(AppTab.queue) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(t("REPRODUCIENDO DESDE"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.6f))
                        Text(player.activeQueueName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white, maxLines = 1)
                    }

                    artOrLyrics(22.dp) { side ->
                        Box(Modifier.size(side).scale(scale).shadow(30.dp, RoundedCornerShape(16.dp))) { Artwork(song, Modifier.size(side), 16.dp, level = 2) }
                    }

                    // Título y favorita
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(song.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = white, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                            Text(song.artist, fontSize = 19.sp, color = white.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 3000))
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(white.copy(alpha = 0.12f)).clickable { library.toggleFavorite(song) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (favorite) App.settings.accent.color.lightenTo(0.12f) else white.copy(alpha = 0.85f))
                        }
                    }

                    PlayerScrub(Modifier.padding(top = 18.dp))

                    // Controles principales
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        BigButton(Icons.Rounded.SkipPrevious, 42.dp) { player.previous() }
                        BigButton(playIcon, 72.dp) { player.togglePlayPause() }
                        BigButton(Icons.Rounded.SkipNext, 42.dp) { player.next() }
                    }

                    // Acciones secundarias
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SmallAction(Icons.Rounded.Shuffle, player.isShuffled) { player.toggleShuffle() }
                        SmallAction(repeatIcon, player.repeatMode != RepeatMode.off) { player.cycleRepeat() }
                        SmallAction(Icons.Rounded.FormatQuote, showLyrics) { toggleLyrics() }
                        SmallAction(Icons.Rounded.Speed, player.playbackRate != 1f || player.pitchSemitones != 0f) { showSpeed = true }
                        moreMenu()
                    }
                }
            }
        }
    }

    if (bigArtwork) Dialog(onDismissRequest = { bigArtwork = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { bigArtwork = false }, contentAlignment = Alignment.Center) {
            Artwork(song, Modifier.fillMaxWidth(), 0.dp, level = 2)
        }
    }
    if (showSpeed) SpeedPitchSheet { showSpeed = false }
    if (showSleep) SleepTimerSheet { showSleep = false }
}

private fun Color.compositeOver(bg: Color): Color = androidx.compose.ui.graphics.lerp(bg, this.copy(alpha = 1f), this.alpha)

@Composable
private fun BigButton(icon: ImageVector, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (pressed) 0.88f else 1f, label = "press")
    Box(
        Modifier
            .size(size + 24.dp)
            .scale(s)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false }, onTap = { onClick() })
            },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size)) }
}

@Composable
private fun SmallAction(icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, null, tint = if (active) Color.White else Color.White.copy(alpha = 0.55f), modifier = Modifier.size(24.dp))
    }
}

/** La barra de tiempo lee la posición ella sola: así el resto de la pantalla no se redibuja 4 veces por segundo */
@Composable
private fun PlayerScrub(modifier: Modifier) {
    val player = App.player
    ScrubBar(player.currentTime, player.duration, modifier) { player.seek(it) }
}

/** Barra de tiempo que se ensancha al arrastrarla */
@Composable
fun ScrubBar(time: Double, total: Double, modifier: Modifier = Modifier, onSeek: (Double) -> Unit) {
    val safe = maxOf(total, 1.0)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue.toDouble() else minOf(time, safe)
    val fraction = (shown / safe).toFloat().coerceIn(0f, 1f)
    val height by animateFloatAsState(if (dragging) 10f else 5f, label = "bar")
    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(safe) {
                    detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f) * safe) }
                }
                .pointerInput(safe) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> dragging = true; dragValue = (o.x / size.width).coerceIn(0f, 1f) * safe.toFloat() },
                        onDragEnd = { onSeek(dragValue.toDouble()); dragging = false },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragValue = (change.position.x / size.width).coerceIn(0f, 1f) * safe.toFloat()
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
            Box(Modifier.fillMaxWidth(fraction).height(height.dp).clip(CircleShape).background(Color.White))
        }
        // Al tocar el de la derecha: lo que queda ↔ la duración total. En Ajustes se pueden cambiar de lado.
        val settings = App.settings
        val labelColor = Color.White.copy(alpha = if (dragging) 0.95f else 0.6f)
        val elapsed: @Composable () -> Unit = { Text(shown.mmss(), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = labelColor) }
        val end: @Composable () -> Unit = {
            Text(
                if (settings.timeShowsTotal) safe.mmss() else "-" + maxOf(0.0, safe - shown).mmss(),
                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = labelColor,
                modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { settings.toggleTimeShowsTotal() }.padding(vertical = 6.dp)
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (settings.timeRightOnLeft) end() else elapsed()
            Spacer(Modifier.weight(1f))
            if (settings.timeRightOnLeft) elapsed() else end()
        }
    }
}

/** Velocidad y tono de la reproducción */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedPitchSheet(onDismiss: () -> Unit) {
    val player = App.player
    val palette = LocalPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(t("Velocidad y tono"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
            Row {
                Text(t("Velocidad"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(String.format("%.2f×", player.playbackRate), color = palette.secondary)
            }
            Slider(
                value = player.playbackRate, onValueChange = { player.setSpeed(rate = Math.round(it * 20) / 20f) },
                valueRange = 0.5f..2f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (v in listOf(0.75f, 1f, 1.25f, 1.5f)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.fill).clickable { player.setSpeed(rate = v) }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(if (v == 1f) "1×" else "${v}×", color = accent) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Tono"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(
                    if (player.pitchSemitones == 0f) t("Original") else String.format("%+.0f", player.pitchSemitones) + " " + t("semitonos"),
                    color = palette.secondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text(t("Subir o bajar el tono"), fontSize = 15.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { player.setSpeed(pitch = player.pitchSemitones - 1) }) { Text("−", fontSize = 22.sp, color = accent) }
                TextButton(onClick = { player.setSpeed(pitch = player.pitchSemitones + 1) }) { Text("+", fontSize = 22.sp, color = accent) }
            }
            Text(t("Cambiar la velocidad no cambia el tono, y al revés. Útil para practicar o sacar una canción de oído."), fontSize = 13.sp, color = palette.secondary)
            Spacer(Modifier.height(12.dp))
            TextButton(enabled = player.playbackRate != 1f || player.pitchSemitones != 0f, onClick = { player.setSpeed(1f, 0f) }) {
                Text(t("Volver a lo normal"), color = accent)
            }
        }
    }
}

/** Temporizador para dormir: por minutos, al acabar la canción o tras varias canciones */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(onDismiss: () -> Unit) {
    val player = App.player
    val palette = LocalPalette.current
    var songCount by remember { mutableIntStateOf(3) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item { Text(t("Temporizador"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            if (player.sleepTimerActive) item {
                val end = player.sleepEnd
                val left = player.sleepSongsLeft
                val status = when {
                    end != null -> tf("Se parará dentro de %@", (maxOf(0L, end - now) / 1000.0).mmss())
                    left == 1 -> t("Se parará al acabar esta canción")
                    left != null -> tf("Se parará tras %lld canciones", left)
                    else -> ""
                }
                Group {
                    SettingRow(status, Icons.Rounded.Bedtime, accent)
                    RowDivider()
                    SettingRow(t("Cancelar temporizador"), titleColor = Color(0xFFFF3B30), onClick = { player.cancelSleepTimer(); onDismiss() })
                }
            }
            item {
                Group(t("Parar dentro de…")) {
                    listOf(5, 10, 15, 20, 30, 45, 60, 90, 120).forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        val label = if (m < 60) tf("%lld minutos", m) else if (m % 60 == 0) "${m / 60} h" else tf("%lld h %lld min", m / 60, m % 60)
                        SettingRow(label, onClick = { player.setSleepTimer(m); onDismiss() })
                    }
                }
            }
            item {
                Group(t("Parar por canciones")) {
                    SettingRow(t("Al acabar la canción actual"), onClick = { player.setSleepAfterSongs(1); onDismiss() })
                    RowDivider()
                    SettingRow(tf("Tras %lld canciones", songCount)) {
                        TextButton(onClick = { if (songCount > 2) songCount-- }) { Text("−", fontSize = 20.sp, color = accent) }
                        TextButton(onClick = { if (songCount < 50) songCount++ }) { Text("+", fontSize = 20.sp, color = accent) }
                    }
                    RowDivider()
                    SettingRow(tf("Parar tras %lld canciones", songCount), titleColor = accent, onClick = { player.setSleepAfterSongs(songCount); onDismiss() })
                }
            }
            item {
                Group(footer = t("Los últimos 15 segundos la música se va apagando en vez de cortarse de golpe.")) {
                    ToggleRow(t("Bajar el volumen poco a poco al final"), player.sleepFadeOut) { player.changeSleepFadeOut(it) }
                }
            }
        }
    }
}
