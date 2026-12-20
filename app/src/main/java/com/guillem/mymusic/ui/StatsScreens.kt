package com.guillem.mymusic.ui

import androidx.compose.material.icons.rounded.PlayArrow
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.StatsStore
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch
import java.io.File

/** Más reproducidas: semana, mes, año o siempre. Toca el título del periodo para elegir año → mes → semana. */
@Composable
fun StatsScreen() {
    val stats = App.stats
    val library = App.library
    val player = App.player
    val palette = LocalPalette.current
    var selected by remember { mutableStateOf<StatsStore.StatsRange?>(null) }
    var picker by remember { mutableStateOf(false) }
    var cards by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf(false) }
    val range = selected ?: stats.range(StatsStore.Period.month)
    val summary = stats.summary(range, library.songs, library::splitArtists)
    val topSongs = summary.topSongs.map { it.song }

    ScreenFrame(t("Más reproducidas"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            item {
                Segmented(StatsStore.Period.entries.map { it to it.label }, range.kind, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    selected = stats.range(it)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (range.kind != StatsStore.Period.all) IconButton(onClick = { selected = stats.shifted(range, -1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = accent)
                    } else Spacer(Modifier.size(48.dp))
                    Row(Modifier.weight(1f).clickable { picker = true }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(stats.title(range), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center, color = palette.primary)
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = palette.primary)
                    }
                    if (range.kind != StatsStore.Period.all) IconButton(enabled = !stats.isCurrentOrFuture(range), onClick = { selected = stats.shifted(range, 1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = if (stats.isCurrentOrFuture(range)) palette.tertiary else accent)
                    } else Spacer(Modifier.size(48.dp))
                }
                // Tarjeta resumen (estilo "wrapped")
                Column(
                    Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF2D55), Color(0xFFAF52DE), Color(0xFF5856D6))))
                        .padding(16.dp)
                ) {
                    Text(stats.title(range).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.height(10.dp))
                    Row {
                        StatTile("${summary.minutes}", t("minutos"), Modifier.weight(1f))
                        StatTile("${summary.plays}", t("escuchas"), Modifier.weight(1f))
                        StatTile("${summary.uniqueSongs}", t("canciones"), Modifier.weight(1f))
                    }
                    summary.topSongs.firstOrNull()?.let { top ->
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.15f)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(top.song, Modifier.size(44.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t("Tu canción nº 1"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f))
                                Text(top.song.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${top.count}×", fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
                // Resumen animado, pantalla a pantalla
                if (summary.plays > 0) Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFAF52DE)).clickable { story = true }.padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(t("Ver mi resumen"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
                if (summary.plays > 0) Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFAF52DE).copy(alpha = 0.18f)).clickable { cards = true }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Style, null, tint = Color(0xFFAF52DE))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Crear tarjetas para compartir"), color = Color(0xFFAF52DE), fontWeight = FontWeight.SemiBold)
                }
            }
            if (summary.plays == 0) {
                item { Box(Modifier.height(300.dp)) { EmptyState(t("Sin escuchas en este periodo"), t("Una canción cuenta cuando escuchas al menos la mitad."), Icons.Rounded.BarChart) } }
            } else {
                if (summary.topArtists.isNotEmpty()) {
                    item { ListHeader(t("Artistas más escuchados")) }
                    items(summary.topArtists.take(5).size) { i ->
                        val a = summary.topArtists[i]
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RankBadge(i + 1)
                            Spacer(Modifier.width(10.dp))
                            ArtistPhoto(a.name, null, 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, fontWeight = FontWeight.Medium, fontSize = 16.sp, maxLines = 1, color = palette.primary)
                                Text(tf("%lld canciones", a.songs), fontSize = 12.sp, color = palette.secondary)
                            }
                            Text("${a.minutes} min", fontSize = 14.sp, color = palette.secondary)
                        }
                    }
                }
                item { ListHeader(t("Canciones más escuchadas")) }
                item { PlayShuffleButtons(topSongs, t("Más reproducidas"), Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
                items(summary.topSongs.size, key = { summary.topSongs[it].song.id }) { i ->
                    val item = summary.topSongs[i]
                    SongRow(item.song, { player.play(topSongs, i, t("Más reproducidas")) },
                        leading = { RankBadge(i + 1); Spacer(Modifier.width(10.dp)) },
                        trailing = { Text("${item.count}×", fontSize = 14.sp, color = palette.secondary, modifier = Modifier.padding(start = 8.dp)) })
                }
            }
        }
    }
    if (picker) PeriodPickerSheet({ picker = false }) { selected = it }
    if (cards) ShareCardsSheet(stats.title(range), summary) { cards = false }
    if (story) WrappedStory(stats.title(range), summary) { story = false }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f))
    }
}

/** Número de puesto (oro, plata y bronce para los tres primeros) */
@Composable
fun RankBadge(rank: Int) {
    val color = when (rank) { 1 -> Color(0xFFFFCC00); 2 -> Color(0xFFB3B3B3); 3 -> Color(0xFFFF9500); else -> Color.Transparent }
    Box(Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = if (rank <= 3) 0.9f else 0f)), contentAlignment = Alignment.Center) {
        Text("$rank", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (rank <= 3) Color.Black.copy(alpha = 0.75f) else LocalPalette.current.secondary)
    }
}

/** Selector rápido: años → meses → semanas, con las escuchas de cada periodo */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPickerSheet(onDismiss: () -> Unit, onSelect: (StatsStore.StatsRange) -> Unit) {
    val stats = App.stats
    val palette = LocalPalette.current
    val path = remember { mutableStateListOf<StatsStore.StatsRange>() }
    fun choose(r: StatsStore.StatsRange) { onSelect(r); onDismiss() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (path.isNotEmpty()) IconButton(onClick = { path.removeAt(path.lastIndex) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = accent) }
            else Spacer(Modifier.size(48.dp))
            Text(path.lastOrNull()?.let { stats.title(it) } ?: t("Elegir periodo"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(t("Cerrar"), color = accent) }
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            val level = path.lastOrNull()
            when (level?.kind) {
                null -> {
                    item { PeriodRow(t("Desde siempre"), stats.events.size, true) { choose(stats.range(StatsStore.Period.all)) } }
                    item { SectionHeader(t("Años")) }
                    val years = stats.years()
                    items(years.size) { i -> PeriodRow(stats.title(years[i].range), years[i].count) { path.add(years[i].range) } }
                }
                StatsStore.Period.year -> {
                    val level = level!!
                    val months = stats.months(level)
                    item { PeriodRow(tf("Todo %@", stats.title(level)), months.sumOf { it.count }, true) { choose(level) } }
                    item { SectionHeader(t("Meses")) }
                    items(months.size) { i -> PeriodRow(stats.shortTitle(months[i].range), months[i].count) { path.add(months[i].range) } }
                }
                else -> {
                    val level = level!!
                    item { PeriodRow(tf("Todo %@", stats.shortTitle(level).lowercase()), stats.count(level), true) { choose(level) } }
                    item { SectionHeader(t("Semanas")) }
                    val weeks = stats.weeks(level)
                    items(weeks.size) { i -> PeriodRow(stats.shortTitle(weeks[i].range), weeks[i].count) { choose(weeks[i].range) } }
                }
            }
        }
    }
}

// MARK: - Tarjetas para compartir (tipo Wrapped)

enum class CardTheme(val colors: List<Color>) {
    sunset(listOf(Color(0xFFFF2D55), Color(0xFFAF52DE), Color(0xFF5856D6))),
    ocean(listOf(Color(0xFF00BFD9), Color(0xFF007AFF), Color(0xFF1F1A73))),
    fire(listOf(Color(0xFFFFCC00), Color(0xFFFF9500), Color(0xFFFF3B30))),
    forest(listOf(Color(0xFF8CD959), Color(0xFF1A8C66), Color(0xFF0D4040))),
    night(listOf(Color(0xFF404040), Color(0xFF1A1A1A), Color.Black)),
    gold(listOf(Color(0xFFFFD966), Color(0xFFD98C26), Color(0xFF73400D))),
    candy(listOf(Color(0xFFFF8CBF), Color(0xFF9980FF), Color(0xFF59CCFF)));

    val brush get() = Brush.linearGradient(colors)
}

/** Hoja con las dos tarjetas (canciones y artistas), para elegir colores y guardarlas como foto */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareCardsSheet(title: String, summary: StatsStore.Summary, onDismiss: () -> Unit) {
    val settings = App.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableStateOf(runCatching { CardTheme.valueOf(settings.getString("cardTheme", "sunset")) }.getOrDefault(CardTheme.sunset)) }
    val pager = rememberPagerState { 2 }
    val layers = listOf(rememberGraphicsLayer(), rememberGraphicsLayer())

    suspend fun render(): Bitmap = layers[pager.currentPage].toImageBitmap().asAndroidBitmap()

    fun save() = scope.launch {
        val bmp = render()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "MyMusic-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/My Music")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        val ok = uri != null && context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
        Toast.makeText(context, if (ok) t("Guardada en la galería") else "Error", Toast.LENGTH_SHORT).show()
    }

    fun share() = scope.launch {
        val bmp = render()
        val file = File(context.cacheDir, "tarjeta.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, t("Mis más escuchadas")))
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("Tarjetas"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            HorizontalPager(pager, Modifier.fillMaxWidth().height(480.dp)) { page ->
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val k = minOf(maxWidth.value / 380f, maxHeight.value / 640f, 1.2f)
                    Box(Modifier.scale(k)) {
                        ShareCard(page == 0, title, summary, theme, Modifier.drawWithContent {
                            layers[page].record { this@drawWithContent.drawContent() }
                            drawLayer(layers[page])
                        })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                repeat(2) { i -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (pager.currentPage == i) LocalPalette.current.primary else LocalPalette.current.tertiary)) }
            }
            // Colores
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(CardTheme.entries) { th ->
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(th.brush)
                            .then(if (th == theme) Modifier.border(3.dp, LocalPalette.current.primary, CircleShape) else Modifier)
                            .clickable { theme = th; settings.putString("cardTheme", th.name) }
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentPill(t("Guardar en la galería"), Icons.Rounded.Download, Modifier.weight(1f)) { save() }
                AccentPill(t("Compartir"), Icons.Rounded.Share, Modifier.weight(1f)) { share() }
            }
        }
    }
}

/** La tarjeta en sí (9:16, como una historia de Instagram) */
@Composable
internal fun ShareCard(songs: Boolean, title: String, summary: StatsStore.Summary, theme: CardTheme, modifier: Modifier) {
    val white = Color.White
    val rounded = FontFamily.Default
    Box(
        modifier
            .requiredSize(340.dp, 604.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(theme.brush)
    ) {
        // Manchas de luz difuminadas para dar profundidad
        Box(Modifier.offset(160.dp, (-80).dp).size(260.dp).blur(60.dp).clip(CircleShape).background(white.copy(alpha = 0.22f)))
        Box(Modifier.offset((-110).dp, 400.dp).size(300.dp).blur(70.dp).clip(CircleShape).background(theme.colors.first().copy(alpha = 0.55f)))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (theme.colors.first().luminance() > 0.4f) 0.28f else 0.12f)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f))))

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 22.dp)) {
            Row(
                Modifier.clip(CircleShape).background(white.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = white, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(4.dp))
                Text("MY MUSIC", fontSize = 10.sp, fontWeight = FontWeight.Black, color = white, letterSpacing = 1.2.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(if (songs) t("Canciones más escuchadas") else t("Artistas más escuchados"), fontSize = 24.sp, fontWeight = FontWeight.Black, color = white, maxLines = 1, fontFamily = rounded)
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.8f))
            Spacer(Modifier.height(12.dp))
            // El nº 1 en grande
            val top = if (songs) summary.topSongs.firstOrNull()?.let { Triple(it.song as Song?, it.song.title, Pair(it.song.artist, tf("%lld veces", it.count))) }
            else summary.topArtists.firstOrNull()?.let { Triple(null as Song?, it.name, Pair(tf("%lld canciones", it.songs), "${it.minutes} min")) }
            if (top != null) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(white.copy(alpha = 0.14f)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    if (songs) Artwork(top.first, Modifier.size(64.dp), 12.dp) else ArtistPhoto(top.second, null, 64.dp)
                    Box(Modifier.offset((-8).dp, (-8).dp).size(28.dp).clip(CircleShape).background(white), contentAlignment = Alignment.Center) {
                        Text("1", fontWeight = FontWeight.Black, fontSize = 15.sp, color = theme.colors.last())
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(top.second, fontWeight = FontWeight.Black, fontSize = 17.sp, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(top.third.first, fontSize = 13.sp, color = white.copy(alpha = 0.8f), maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Text(top.third.second, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = white,
                        modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.22f)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            // Del 2 al 10
            val rows = if (songs) summary.topSongs.take(10).drop(1).map { Triple(it.song as Song?, it.song.title to it.song.artist, tf("%lld veces", it.count)) }
            else summary.topArtists.take(10).drop(1).map { Triple(null as Song?, it.name to tf("%lld canciones", it.songs), "${it.minutes} min") }
            rows.forEachIndexed { i, (song, names, trailing) ->
                Row(Modifier.fillMaxWidth().height(31.dp).padding(vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 2}", fontWeight = FontWeight.Black, fontSize = 14.sp, color = white.copy(alpha = 0.9f), textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
                    Spacer(Modifier.width(6.dp))
                    if (songs) Artwork(song, Modifier.size(28.dp), 5.dp) else ArtistPhoto(names.first, null, 28.dp)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(names.first, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(names.second, fontSize = 10.5.sp, color = white.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(trailing, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.85f))
                }
                Spacer(Modifier.height(5.dp))
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((v, l) in listOf("${summary.minutes}" to t("minutos"), "${summary.plays}" to t("escuchas"), "${summary.uniqueSongs}" to t("canciones"))) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(white.copy(alpha = 0.14f)).padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(v, fontWeight = FontWeight.Black, fontSize = 17.sp, color = white)
                        Text(l, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodRow(title: String, count: Int, bold: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(title, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(tf("%lld escuchas", count), fontSize = 14.sp, color = LocalPalette.current.secondary)
    }
}
