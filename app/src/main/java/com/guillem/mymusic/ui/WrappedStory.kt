package com.guillem.mymusic.ui

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Playlist
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.StatsStore
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Música de fondo del resumen: un trozo de una canción distinta en cada pantalla,
 * pasando de una a otra con un fundido (como el Wrapped de Spotify).
 */
private class StoryMusic(private val context: android.content.Context, private val scope: CoroutineScope) {
    private var current: ExoPlayer? = null
    private var currentID: String? = null
    private var fadeJob: Job? = null
    var muted = false
        set(v) { field = v; current?.let { fade(it, if (v) 0f else 1f, 400) } }

    fun play(song: Song?) {
        if (song == null || song.id == currentID) return
        currentID = song.id
        current?.let { old -> fadeOutAndRelease(old) }
        val p = ExoPlayer.Builder(context).build()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(song.file)))
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.volume = 0f
        p.prepare()
        // Empieza hacia el estribillo (más o menos a un tercio)
        p.seekTo((song.duration * 0.33 * 1000).toLong())
        p.play()
        current = p
        fade(p, if (muted) 0f else 1f, 1000)
    }

    fun pause() { current?.pause() }
    fun resume() { current?.play() }

    fun stop() {
        current?.let { fadeOutAndRelease(it) }
        current = null
        currentID = null
    }

    private fun fade(p: ExoPlayer, to: Float, ms: Int) {
        if (p === current) fadeJob?.cancel()
        val job = scope.launch {
            val from = p.volume
            val steps = (ms / 40).coerceAtLeast(1)
            for (i in 1..steps) {
                p.volume = from + (to - from) * i / steps
                delay(40)
            }
        }
        if (p === current) fadeJob = job
    }

    private fun fadeOutAndRelease(p: ExoPlayer) {
        scope.launch {
            val from = p.volume
            for (i in 1..22) { p.volume = from * (1f - i / 22f); delay(40) }
            p.release()
        }
    }
}

private sealed interface Slide {
    data object Intro : Slide
    data object Minutes : Slide
    data object Plays : Slide
    data object TopSong : Slide
    data object TopSongs : Slide
    data object ArtistsIntro : Slide
    data class Artist(val i: Int) : Slide
    data object TopArtists : Slide
    data object AlbumsIntro : Slide
    data class AlbumN(val i: Int) : Slide
    data object Albums : Slide
    data object PlaylistS : Slide
    data object Genre : Slide
    data object Outro : Slide
}

private class TopAlbum(val name: String, val artist: String, val plays: Int, val minutes: Int, val songs: List<StatsStore.RankedSong>) {
    val best: Song get() = songs[0].song
}

/** Datos del resumen (todo se calcula una vez) */
private class StoryData(val summary: StatsStore.Summary) {
    private val library = App.library

    fun topSongs(artist: String): List<StatsStore.RankedSong> {
        val exact = summary.topSongs.filter { r -> library.splitArtists(r.song.artist).any { it.equals(artist, ignoreCase = true) } }
        val list = exact.ifEmpty { summary.topSongs.filter { it.song.artist.contains(artist, ignoreCase = true) } }
        return list.take(5)
    }

    val topGenre: Pair<String, Int>? = run {
        val counts = HashMap<String, Int>()
        for (item in summary.topSongs) {
            val g = item.song.genre?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            counts[g] = (counts[g] ?: 0) + item.count
        }
        counts.maxByOrNull { it.value }?.toPair()
    }

    val topAlbums: List<TopAlbum> = run {
        data class G(val name: String, val artist: String, var plays: Int, val songs: MutableList<StatsStore.RankedSong>)
        val groups = LinkedHashMap<String, G>()
        for (item in summary.topSongs) {
            val s = item.song
            if (s.album == "Álbum desconocido" || library.isSingle(s)) continue
            val artist = s.albumArtist ?: s.artist
            val key = s.album.lowercase() + "|" + artist.lowercase()
            val g = groups.getOrPut(key) { G(s.album, artist, 0, ArrayList()) }
            g.plays += item.count
            g.songs.add(item)
        }
        groups.values.sortedByDescending { it.plays }.take(5).map { g ->
            val songs = g.songs.sortedByDescending { it.count }
            val secs = songs.sumOf { it.count * it.song.duration }
            TopAlbum(g.name, g.artist, g.plays, (secs / 60).toInt(), songs.take(5))
        }
    }

    val topPlaylist: Triple<Playlist, Int, List<Song>>? = run {
        val counts = summary.topSongs.associate { it.song.id to it.count }
        val best = library.playlists.map { p -> p to p.songIDs.sumOf { counts[it] ?: 0 } }.maxByOrNull { it.second }
        if (best == null || best.second <= 0) null
        else Triple(best.first, best.second, library.songsIn(best.first).sortedByDescending { counts[it.id] ?: 0 })
    }

    val slides: List<Slide> = buildList {
        add(Slide.Intro); add(Slide.Minutes); add(Slide.Plays)
        if (summary.topSongs.isNotEmpty()) add(Slide.TopSong)
        if (summary.topSongs.size > 1) add(Slide.TopSongs)
        val artists = minOf(5, summary.topArtists.size)
        if (artists > 0) {
            add(Slide.ArtistsIntro)
            // Del 5.º al 1.º, para acabar con el favorito
            for (i in artists - 1 downTo 0) add(Slide.Artist(i))
        }
        if (artists > 1) add(Slide.TopArtists)
        if (topAlbums.isNotEmpty()) {
            add(Slide.AlbumsIntro)
            for (i in topAlbums.size - 1 downTo 0) add(Slide.AlbumN(i))
        }
        if (topAlbums.size > 1) add(Slide.Albums)
        if (topPlaylist != null) add(Slide.PlaylistS)
        if (topGenre != null) add(Slide.Genre)
        add(Slide.Outro)
    }

    /**
     * Canción de fondo de cada pantalla. Las de "lo más escuchado" ponen SU más escuchada
     * aunque se repita; el resto coge canciones que aún no hayan sonado.
     */
    val slideSongs: Map<Slide, Song> = run {
        val used = HashSet<String>()
        val result = HashMap<Slide, Song>()
        val ranked = summary.topSongs.map { it.song }
        fun best(candidates: List<Song>, slide: Slide) {
            if (result.containsKey(slide)) return
            val pick = candidates.firstOrNull() ?: return
            used.add(pick.id); result[slide] = pick
        }
        fun take(candidates: List<Song>, slide: Slide) {
            if (result.containsKey(slide)) return
            val pick = candidates.firstOrNull { it.id !in used } ?: candidates.firstOrNull() ?: return
            used.add(pick.id); result[slide] = pick
        }
        best(ranked.take(1), Slide.TopSong)
        take(ranked.drop(1).take(4), Slide.TopSongs)
        for (i in 0 until minOf(5, summary.topArtists.size)) best(topSongs(summary.topArtists[i].name).map { it.song }, Slide.Artist(i))
        val fromTopArtists = summary.topArtists.take(5).flatMap { topSongs(it.name) }.sortedByDescending { it.count }.map { it.song }
        take(fromTopArtists, Slide.TopArtists)
        take(fromTopArtists, Slide.ArtistsIntro)
        for ((i, a) in topAlbums.withIndex()) best(a.songs.map { it.song }, Slide.AlbumN(i))
        val fromTopAlbums = topAlbums.flatMap { it.songs }.sortedByDescending { it.count }.map { it.song }
        take(fromTopAlbums, Slide.Albums)
        take(fromTopAlbums, Slide.AlbumsIntro)
        topPlaylist?.let { best(it.third, Slide.PlaylistS) }
        topGenre?.let { g -> best(ranked.filter { it.genre == g.first }, Slide.Genre) }
        for (s in slides) take(ranked, s)
        result
    }
}

/** Resumen animado tipo "Wrapped": pantallas que pasan solas, una por dato, con música de fondo */
@Composable
fun WrappedStory(title: String, summary: StatsStore.Summary, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings = App.settings
    val player = App.player
    val scope = rememberCoroutineScope()
    val data = remember(summary) { StoryData(summary) }
    val slides = data.slides
    val music = remember { StoryMusic(context.applicationContext, App.scope) }
    var index by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(settings.getBool("storyMuted", false)) }
    var paused by remember { mutableStateOf(false) }
    var cards by remember { mutableStateOf(false) }
    // El avance de la barrita va aparte, para no redibujar la pantalla entera 20 veces por segundo
    val progress = remember { mutableFloatStateOf(0f) }
    val theme = remember { runCatching { CardTheme.valueOf(settings.getString("cardTheme", "sunset")) }.getOrDefault(CardTheme.sunset) }
    val current = slides[index.coerceIn(0, slides.lastIndex)]

    fun go(step: Int) {
        val next = index + step
        if (next < 0) { progress.floatValue = 0f; return }
        if (next >= slides.size) { onDismiss(); return }
        index = next
        progress.floatValue = 0f
    }

    // Si sonaba algo, se pausa y se vuelve a poner al cerrar
    DisposableEffect(Unit) {
        val wasPlaying = player.isPlaying
        if (wasPlaying) player.pause()
        music.muted = muted
        onDispose {
            music.stop()
            if (wasPlaying) player.resume()
        }
    }
    LaunchedEffect(index) { music.play(data.slideSongs[current]) }
    LaunchedEffect(paused) { if (paused) music.pause() else music.resume() }
    LaunchedEffect(index, paused) {
        if (paused || current == Slide.Outro) return@LaunchedEffect
        while (isActive) {
            delay(50)
            progress.floatValue += 0.05f / 6f
            if (progress.floatValue >= 1f) { go(1); break }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onDismiss() }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AnimatedContent(index, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) }, label = "bg") { i ->
                val s = slides[i.coerceIn(0, slides.lastIndex)]
                StoryBackdrop(data.slideSongs[s], theme.colors, when (s) {
                    Slide.Intro, Slide.Outro, Slide.ArtistsIntro, Slide.AlbumsIntro -> 1
                    Slide.Minutes, Slide.Plays, Slide.Genre -> 2
                    else -> 0
                })
            }
            AnimatedContent(
                index,
                transitionSpec = {
                    (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 300f)) { it } + fadeIn(tween(300))) togetherWith
                        (scaleOut(targetScale = 0.92f) + fadeOut(tween(300)))
                },
                label = "slide",
                modifier = Modifier.fillMaxSize()
            ) { i ->
                val s = slides[i.coerceIn(0, slides.lastIndex)]
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 28.dp, end = 28.dp, top = 56.dp, bottom = 32.dp)) {
                    SlideContent(s, data, title, theme, data.slideSongs[s], onCards = { cards = true }, onReplay = { index = 0; progress.floatValue = 0f }, onClose = onDismiss)
                }
            }
            // Toques: izquierda atrás, derecha adelante; mantener pulsado pausa
            if (current != Slide.Outro) Box(
                Modifier.fillMaxSize().pointerInput(index) {
                    detectTapGestures(
                        onPress = {
                            val job = scope.launch { delay(250); paused = true }
                            tryAwaitRelease()
                            job.cancel()
                            paused = false
                        },
                        onTap = { o -> go(if (o.x < size.width / 2) -1 else 1) }
                    )
                }
            )
            // Barritas de arriba, sonido y cerrar
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (i in slides.indices) {
                        Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                            val f = if (i < index) 1f else if (i == index) progress.floatValue else 0f
                            Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(3.dp).background(Color.White))
                        }
                    }
                }
                IconButton(onClick = { muted = !muted; music.muted = muted; settings.putBool("storyMuted", muted) }) {
                    Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, t("Cerrar"), tint = Color.White) }
            }
        }
    }
    if (cards) ShareCardsSheet(title, summary) { cards = false }
}

// MARK: - Pantallas

@Composable
private fun SlideContent(s: Slide, data: StoryData, title: String, theme: CardTheme, song: Song?, onCards: () -> Unit, onReplay: () -> Unit, onClose: () -> Unit) {
    val summary = data.summary
    val playingID = song?.id
    when (s) {
        Slide.Intro -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Appear(100, 0.3f) {
                Box(Modifier.height(220.dp), contentAlignment = Alignment.Center) {
                    PulseRings()
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(96.dp))
                }
            }
            Appear(600) { Text(title.uppercase(), fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(18.dp))
            Appear(1000) { GlowText(t("Tu música, en resumen"), 44) }
            Spacer(Modifier.height(60.dp))
            Appear(1800) { Text(t("Toca para avanzar"), fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f)) }
        }
        Slide.Minutes -> BigNumber(t("Has escuchado"), summary.minutes, t("minutos de música"), if (summary.minutes >= 60) tf("Eso son %lld horas.", summary.minutes / 60) else null)
        Slide.Plays -> BigNumber(t("Le has dado al play"), summary.plays, t("veces"), tf("%lld canciones distintas", summary.uniqueSongs))
        Slide.TopSong -> summary.topSongs.firstOrNull()?.let { top ->
            Hero(t("Tu canción del momento"), 1, top.song.title, top.song.artist, listOf(tf("%lld veces", top.count)), confetti = true) {
                SwayingArtwork(top.song, 250.dp)
            }
        }
        Slide.TopSongs -> Ranking(t("Canciones más escuchadas"), summary.topSongs.take(5).map {
            RankRow(it.song.title, it.song.artist, tf("%lld veces", it.count), it.song, null, playing = it.song.id == playingID)
        })
        Slide.ArtistsIntro -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Appear(100) { Text(t("Ahora, los artistas"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f)) }
            Spacer(Modifier.height(20.dp))
            Appear(600, 0.5f) { GlowText(tf("Tu top %lld", minOf(5, summary.topArtists.size)), 64) }
            Spacer(Modifier.height(20.dp))
            Appear(1200) {
                Row(horizontalArrangement = Arrangement.spacedBy((-18).dp)) {
                    for (a in summary.topArtists.take(5).reversed()) Box(Modifier.border(2.dp, Color.White, CircleShape)) { ArtistPhoto(a.name, null, 64.dp) }
                }
            }
        }
        is Slide.Artist -> {
            val a = summary.topArtists[s.i]
            val songs = data.topSongs(a.name)
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    Appear(100) { Kicker(if (s.i == 0) t("Tu artista favorito") else tf("Tu artista nº %lld", s.i + 1)) }
                    Appear(400, 0.5f) {
                        Box {
                            Box(contentAlignment = Alignment.Center) {
                                PulseRings(Modifier.size(140.dp))
                                Box(Modifier.shadow(20.dp, CircleShape).border(3.dp, Color.White.copy(alpha = 0.8f), CircleShape)) { ArtistPhoto(a.name, songs.firstOrNull()?.song, 140.dp) }
                            }
                            RankPill(s.i + 1, 24, Modifier.offset((-10).dp, (-6).dp))
                        }
                    }
                    Appear(800) { GlowText(a.name, 30, maxLines = 1) }
                    Appear(1100) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Pill("${a.minutes} min"); Pill(tf("%lld canciones", a.songs)) } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        songs.forEachIndexed { j, item ->
                            Appear(1600 + j * 300) { SongLine(j + 1, item, playingID, withArt = true) }
                        }
                    }
                }
                if (s.i == 0) Confetti()
            }
        }
        Slide.TopArtists -> Ranking(t("Artistas más escuchados"), summary.topArtists.take(5).map {
            RankRow(it.name, tf("%lld canciones", it.songs), "${it.minutes} min", null, it.name, playing = song?.artist?.contains(it.name, ignoreCase = true) == true)
        })
        Slide.AlbumsIntro -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val albums = data.topAlbums
            Appear(100) { Text(t("Y ahora, los álbumes"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f)) }
            Spacer(Modifier.height(20.dp))
            Appear(600, 0.5f) { GlowText(tf("Tu top %lld", albums.size), 64) }
            Spacer(Modifier.height(30.dp))
            Appear(1200) {
                // Las carátulas en abanico
                Box(Modifier.height(170.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val mid = albums.size / 2
                    for ((i, a) in albums.withIndex().reversed()) {
                        Box(
                            Modifier.offset(x = ((i - mid) * 46).dp, y = (abs(i - mid) * 10).dp).rotate((i - mid) * 9f).shadow(10.dp, RoundedCornerShape(10.dp))
                        ) { Artwork(a.best, Modifier.size(110.dp), 10.dp, level = 1) }
                    }
                }
            }
        }
        is Slide.AlbumN -> {
            val a = data.topAlbums[s.i]
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    Appear(100) { Kicker(if (s.i == 0) t("Tu álbum favorito") else tf("Tu álbum nº %lld", s.i + 1)) }
                    Appear(400, 0.5f) {
                        Box {
                            Box(contentAlignment = Alignment.Center) { PulseRings(Modifier.size(160.dp)); SwayingArtwork(a.best, 160.dp) }
                            RankPill(s.i + 1, 24, Modifier.offset((-14).dp, (-10).dp))
                        }
                    }
                    Appear(800) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            GlowText(a.name, 28, maxLines = 1)
                            Text(a.artist, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                        }
                    }
                    Appear(1100) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Pill(tf("%lld veces", a.plays)); Pill("${a.minutes} min") } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        a.songs.forEachIndexed { j, item -> Appear(1600 + j * 300) { SongLine(j + 1, item, playingID, withArt = false) } }
                    }
                }
                if (s.i == 0) Confetti()
            }
        }
        Slide.Albums -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            Appear(100) { GlowText(t("Tus álbumes más escuchados"), 30, align = TextAlign.Start) }
            data.topAlbums.forEachIndexed { i, a ->
                Appear(500 + i * 350) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = if (i == 0) 0.22f else 0.14f)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.width(26.dp))
                        Artwork(a.best, Modifier.size(if (i == 0) 70.dp else 56.dp), 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.artist, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Star, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                Text(" " + a.best.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(tf("%lld veces", a.plays), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
        Slide.PlaylistS -> data.topPlaylist?.let { (p, plays, songs) ->
            Hero(t("Tu playlist más escuchada"), null, p.name, songs.firstOrNull()?.let { tf("La que más: %@", it.title) },
                listOf(tf("%lld escuchas", plays), tf("%lld canciones", p.songIDs.size)), confetti = false) {
                Box(Modifier.graphicsLayer { rotationY = -8f; cameraDistance = 12f * density }) { PlaylistCover(p, 230.dp) }
            }
        }
        Slide.Genre -> data.topGenre?.let { g ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Appear(100) { Text(t("Lo que más suena es"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f)) }
                Spacer(Modifier.height(18.dp))
                Appear(600, 0.4f) { GlowText(g.first, 60, maxLines = 2) }
                Spacer(Modifier.height(18.dp))
                Appear(1200) { Pill(tf("%lld veces", g.second)) }
            }
        }
        Slide.Outro -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Appear(100) { GlowText(t("Tu resumen"), 32) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Appear(400, 0.85f) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val k = minOf(maxWidth.value / 340f, maxHeight.value / 604f)
                        Box(Modifier.scale(k).shadow(20.dp, RoundedCornerShape(28.dp))) { ShareCard(true, title, summary, theme, Modifier) }
                    }
                }
            }
            Appear(800) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        Modifier.fillMaxWidth().clip(CircleShape).background(Color.White).clickable(onClick = onCards).padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = theme.colors.last())
                        Text("  " + t("Guardar o compartir tarjetas"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = theme.colors.last())
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Row(Modifier.clickable(onClick = onReplay), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Replay, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(" " + t("Ver otra vez"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        Row(Modifier.clickable(onClick = onClose), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(" " + t("Cerrar"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Piezas

@Composable
private fun Kicker(text: String) {
    Text(text.uppercase(), fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
}

/** Texto grande con brillo */
@Composable
private fun GlowText(text: String, size: Int, maxLines: Int = 3, align: TextAlign = TextAlign.Center) {
    Text(
        text, fontSize = size.sp, lineHeight = (size * 1.08f).sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = align,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.45f), Offset.Zero, 24f))
    )
}

@Composable
private fun Pill(text: String) {
    Text(
        text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun RankPill(rank: Int, size: Int, modifier: Modifier) {
    Text(
        "#$rank", fontSize = size.sp, fontWeight = FontWeight.Black, color = Color.Black,
        modifier = modifier.rotate(-8f).clip(CircleShape).background(Color.White).padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

/** Aparece con un poco de retraso, subiendo y (si se pide) creciendo */
@Composable
private fun Appear(delayMs: Int, scale: Float = 1f, content: @Composable () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        p.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 180f))
    }
    Box(Modifier.graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * 24.dp.toPx()
        val k = scale + (1f - scale) * p.value
        scaleX = k; scaleY = k
    }) { content() }
}

/** Un número grande que cuenta desde 0 */
@Composable
private fun BigNumber(lead: String, value: Int, unit: String, footer: String?) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(1600, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Appear(100) { Text(lead, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f)) }
        GlowText("${shown.value.toInt()}", 92, maxLines = 1)
        Appear(400) { Text(unit, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        if (footer != null) Appear(2000) { Pill(footer) }
    }
}

private class RankRow(val title: String, val subtitle: String, val trailing: String, val song: Song?, val artist: String?, val playing: Boolean)

/** Lista del 1 al 5 que va apareciendo fila a fila */
@Composable
private fun Ranking(title: String, rows: List<RankRow>) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Appear(100) { GlowText(title, 32, align = TextAlign.Start) }
        rows.forEachIndexed { i, row ->
            Appear(500 + i * 350) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.width(30.dp))
                    if (row.song != null) Artwork(row.song, Modifier.size(54.dp), 8.dp)
                    else if (row.artist != null) ArtistPhoto(row.artist, null, 54.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            // La que está sonando de fondo
                            if (row.playing) Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                        }
                        Text(row.subtitle, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(row.trailing, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun SongLine(n: Int, item: StatsStore.RankedSong, playingID: String?, withArt: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = if (withArt) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$n", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.width(22.dp))
        if (withArt) { Artwork(item.song, Modifier.size(40.dp), 6.dp); Spacer(Modifier.width(12.dp)) }
        Text(item.song.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (item.song.id == playingID) Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(14.dp))
        Spacer(Modifier.weight(1f))
        Text(tf("%lld veces", item.count), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(start = 6.dp))
    }
}

/** Pantalla de "protagonista": imagen grande, número, nombre y datos */
@Composable
private fun Hero(kicker: String, rank: Int?, title: String, subtitle: String?, pills: List<String>, confetti: Boolean, image: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
            Appear(100) { Kicker(kicker) }
            Appear(450, 0.5f) {
                Box {
                    Box(contentAlignment = Alignment.Center) {
                        PulseRings(Modifier.size(230.dp))
                        Box(Modifier.shadow(24.dp, RoundedCornerShape(14.dp))) { image() }
                    }
                    if (rank != null) RankPill(rank, 34, Modifier.offset((-6).dp, (-6).dp))
                }
            }
            Appear(1000) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlowText(title, 32, maxLines = 2)
                    if (subtitle != null) Text(subtitle, fontSize = 20.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Appear(1500) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { pills.forEach { Pill(it) } } }
        }
        if (confetti) Confetti()
    }
}

/** Carátula que se balancea un poco */
@Composable
private fun SwayingArtwork(song: Song, size: Dp) {
    val tr = rememberInfiniteTransition(label = "sway")
    val tilt by tr.animateFloat(-8f, 8f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt")
    Box(Modifier.graphicsLayer { rotationY = tilt; cameraDistance = 12f * density }) {
        Artwork(song, Modifier.size(size), 14.dp, level = 2)
    }
}

/** Anillos que laten detrás de una foto o carátula */
@Composable
private fun PulseRings(modifier: Modifier = Modifier.size(100.dp)) {
    val tr = rememberInfiniteTransition(label = "rings")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        for (i in 0 until 3) {
            val p = (t + i / 3f) % 1f
            val r = size.minDimension / 2 * (0.6f + p * 1.6f)
            drawCircle(Color.White.copy(alpha = 0.5f * (1f - p)), r, style = Stroke(3.dp.toPx()))
        }
    }
}

/** Lluvia de confeti al aparecer el nº 1 */
@Composable
private fun Confetti() {
    val pieces = remember {
        List(70) {
            listOf(Random.nextFloat(), 0.35f + Random.nextFloat() * 0.35f, -6f + Random.nextFloat() * 12f, 0.7f + Random.nextFloat() * 0.7f) to
                listOf(Color.Yellow, Color(0xFFFF2D55), Color.White, Color(0xFF00C7BE), Color(0xFFFF9500), Color.Cyan).random()
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (time < 5.5f) withFrameMillis { time = (it - start) / 1000f }
    }
    Canvas(Modifier.fillMaxSize()) {
        for ((p, color) in pieces) {
            val lt = time - p[3]
            if (lt <= 0f || lt >= 4f) continue
            val y = -20f + lt * p[1] * size.height
            val x = p[0] * size.width + 18f * sin(lt * 3 + p[2])
            translate(x, y) {
                rotate(lt * p[2] * 57.3f, pivot = Offset.Zero) {
                    drawRect(color.copy(alpha = (1f - lt / 4f).coerceIn(0f, 1f)), Offset(-4.dp.toPx(), -7.dp.toPx()), Size(8.dp.toPx(), 14.dp.toPx()))
                }
            }
        }
    }
}

/**
 * Fondo vivo: el color de la canción que suena con su carátula difuminada moviéndose despacio,
 * manchas de color que flotan (o anillos que se abren) y notitas que suben.
 * style: 0 = carátula, 1 = manchas, 2 = anillos
 */
@Composable
private fun StoryBackdrop(song: Song?, colors: List<Color>, style: Int) {
    val base = if (song != null) artworkColor(song) else colors.first()
    val tr = rememberInfiniteTransition(label = "bg")
    val drift by tr.animateFloat(-1f, 1f, infiniteRepeatable(tween(7000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val ring by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "ring")
    val notes by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "notes")
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(base, colors.last())))) {
        if (style == 0 && song != null) Box(
            Modifier.fillMaxSize().graphicsLayer {
                val k = 1.55f + drift * 0.1f
                scaleX = k; scaleY = k; rotationZ = drift * 5f; alpha = 0.85f
            }.then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(40.dp) else Modifier.graphicsLayer { alpha = 0.45f })
        ) { Artwork(song, Modifier.fillMaxSize(), 0.dp, level = 1) }
        Canvas(Modifier.fillMaxSize()) {
            // Manchas de color
            for (i in 0 until 3) {
                val c = if (i % 2 == 0) colors.first() else base
                val center = Offset(
                    size.width / 2 + drift * (120 + i * 30) * (if (i == 1) -1 else 1) * density,
                    size.height / 2 - drift * (180 + i * 60) * density
                )
                val r = 220 * density
                drawCircle(Brush.radialGradient(listOf(c.copy(alpha = if (style == 0) 0.45f else 0.8f), Color.Transparent), center, r), r, center)
            }
            // Anillos que salen del centro
            if (style == 2) for (i in 0 until 4) {
                val p = (ring + i / 4f) % 1f
                drawCircle(Color.White.copy(alpha = 0.25f * (1f - p)), size.maxDimension * 0.5f * (0.12f + p), center, style = Stroke(2.dp.toPx()))
            }
            // Oscurecer un poco abajo para leer bien
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.55f))))
        }
        // Notitas que suben
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            val w = maxWidth
            for (i in 0 until 7) {
                val p = (notes * (1f + (i % 3) * 0.25f) + i * 0.143f) % 1f
                val x = w * (0.1f + 0.8f * ((i * 0.379f) % 1f))
                val y = h + 40.dp - (h + 80.dp) * p
                Icon(
                    if (i % 3 == 1) Icons.Rounded.Headphones else Icons.Rounded.MusicNote, null,
                    tint = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.offset(x, y).size((18 + (i % 3) * 10).dp).rotate(if (i % 2 == 0) 14f else -14f)
                )
            }
        }
    }
}
