package com.guillem.mymusic.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.guillem.mymusic.App
import com.guillem.mymusic.data.DesignPrefs
import com.guillem.mymusic.data.LyricLine
import com.guillem.mymusic.data.Lyrics
import com.guillem.mymusic.data.LyricsAlign
import com.guillem.mymusic.data.LyricsStore
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.mmss
import com.guillem.mymusic.t
import kotlinx.coroutines.launch

/** Cómo se ve la letra (tamaño, posición y fuente) */
class LyricsStyle(p: DesignPrefs) {
    private val size = p.lyricsSize.coerceIn(0, 2)
    val align = p.lyricsAlign
    val serif = p.lyricsSerif
    fun fontSize(synced: Boolean) = (if (synced) listOf(20, 26, 32) else listOf(17, 20, 24))[size].sp
    val textAlign: TextAlign get() = when (align) { LyricsAlign.leading -> TextAlign.Start; LyricsAlign.center -> TextAlign.Center; LyricsAlign.trailing -> TextAlign.End }
    val family: FontFamily get() = if (serif) FontFamily.Serif else FontFamily.Default
}

/** Letra de la canción que suena (sincronizada si trae tiempos) */
@Composable
fun LyricsPanel(song: Song, onTapBackground: () -> Unit) {
    val prefs = App.settings.prefs
    val style = LyricsStyle(prefs)
    val scope = rememberCoroutineScope()
    var lyrics by remember { mutableStateOf<Lyrics?>(null) }
    var loading by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf(false) }
    var sync by remember { mutableStateOf(false) }
    var appearance by remember { mutableStateOf(false) }
    val white = Color.White

    // Con la letra a la vista la pantalla no se apaga sola
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(song.id, reload) {
        loading = true
        notFound = false
        lyrics = LyricsStore.load(song)
        loading = false
    }

    fun searchOnline() = scope.launch {
        searching = true
        val text = LyricsStore.fetchOnline(song)
        if (text != null) { LyricsStore.saveCustom(text, song.id); reload++ } else notFound = true
        searching = false
    }

    /** Si la letra está mal: se borra (también la del archivo) y se busca otra en internet */
    fun deleteAndSearchAgain() = scope.launch {
        val old = lyrics?.let { LyricsStore.plainText(it.text) }
        LyricsStore.delete(song.id)
        lyrics = null
        searching = true
        val text = LyricsStore.fetchOnline(song)
        if (text != null && LyricsStore.plainText(text) != old) LyricsStore.saveCustom(text, song.id) else notFound = true
        searching = false
        reload++
    }

    Box(Modifier.fillMaxSize()) {
        val l = lyrics
        when {
            loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = white)
            l?.synced != null -> SyncedLyrics(l.synced, style)
            l != null -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .clickable(remember { MutableInteractionSource() }, null) { onTapBackground() }
                    .padding(vertical = 16.dp)
            ) {
                Text(l.text, color = white, fontSize = style.fontSize(false), fontWeight = FontWeight.SemiBold, fontFamily = style.family, textAlign = style.textAlign, modifier = Modifier.fillMaxWidth())
            }
            else -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.FormatQuote, null, tint = white.copy(alpha = 0.6f), modifier = Modifier.size(44.dp))
                Text(t("Esta canción no tiene letra"), color = white, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                if (notFound) Text(t("No la he encontrado en internet."), color = white.copy(alpha = 0.6f), fontSize = 15.sp)
                if (searching) CircularProgressIndicator(color = white)
                else AccentPill(t("Buscar en internet"), Icons.Rounded.Search) { searchOnline() }
                TextButton(onClick = { editor = true }) { Text(t("Escribirla yo"), color = white) }
            }
        }
        if (!loading && l != null) Box(Modifier.align(Alignment.TopEnd)) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(white.copy(alpha = 0.18f)).clickable { menu = true },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.MoreHoriz, null, tint = white, modifier = Modifier.size(18.dp)) }
            DropdownMenu(menu, { menu = false }) {
                MenuItem(t("Editar letra"), Icons.Rounded.Edit) { menu = false; editor = true }
                MenuItem(t("Sincronizar con la canción"), Icons.Rounded.Timer) { menu = false; sync = true }
                MenuItem(t("Apariencia de la letra"), Icons.Rounded.TextFields) { menu = false; appearance = true }
                MenuItem(t("Borrar letra y buscar otra"), Icons.Rounded.Delete, destructive = true) { menu = false; deleteAndSearchAgain() }
            }
        }
    }

    if (editor) LyricsEditor(song, lyrics?.text ?: "") { editor = false; reload++ }
    if (sync) LyricsSyncEditor(song, lyrics?.text ?: "") { sync = false; reload++ }
    if (appearance) LyricsAppearanceSheet { appearance = false }
}

/** Letra con tiempos: resalta la línea actual y se desplaza sola. Toca una línea para saltar ahí. */
@Composable
private fun SyncedLyrics(lines: List<LyricLine>, style: LyricsStyle) {
    val player = App.player
    val time = player.currentTime + 0.3
    val current = lines.indexOfLast { it.time <= time }
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) {
            val viewport = state.layoutInfo.viewportSize.height
            state.animateScrollToItem(current, -(viewport * 0.27f).toInt())
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(top = 12.dp, bottom = 260.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(lines.size, key = { lines[it].id }) { i ->
            val line = lines[i]
            Text(
                line.text.ifEmpty { "♪" },
                color = if (i == current) Color.White else Color.White.copy(alpha = 0.4f),
                fontSize = style.fontSize(true), fontWeight = FontWeight.Bold, fontFamily = style.family,
                textAlign = style.textAlign,
                modifier = Modifier.fillMaxWidth().clickable { player.seek(line.time) }
            )
        }
    }
}

/** Los tres selectores (también salen en Personalización) */
@Composable
fun LyricsAppearanceControls(dark: Boolean = false) {
    val settings = App.settings
    val p = settings.prefs
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Segmented(listOf(0 to "A−", 1 to "A", 2 to "A+"), p.lyricsSize) { v -> settings.update { it.copy(lyricsSize = v) } }
        Segmented(listOf(LyricsAlign.leading to "⇤", LyricsAlign.center to "↔", LyricsAlign.trailing to "⇥"), p.lyricsAlign) { v -> settings.update { it.copy(lyricsAlign = v) } }
        Segmented(listOf(false to "Abc", true to "𝖠𝖻𝖼"), p.lyricsSerif) { v -> settings.update { it.copy(lyricsSerif = v) } }
        val style = LyricsStyle(p)
        Text(
            t("Así se verá la letra"), fontSize = style.fontSize(true), fontWeight = FontWeight.Bold, fontFamily = style.family,
            textAlign = style.textAlign, modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsAppearanceSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(t("Apariencia de la letra"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp))
            LyricsAppearanceControls()
        }
    }
}

/** Pantalla completa con barra arriba (Cancelar · título · acción) */
@Composable
fun FullScreenDialog(title: String, onDismiss: () -> Unit, confirm: String? = null, confirmEnabled: Boolean = true, onConfirm: () -> Unit = {}, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val palette = LocalPalette.current
        Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(t("Cancelar"), color = accent) }
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), color = palette.primary)
                if (confirm != null) TextButton(enabled = confirmEnabled, onClick = onConfirm) {
                    Text(confirm, color = if (confirmEnabled) accent else palette.tertiary, fontWeight = FontWeight.SemiBold)
                } else Spacer(Modifier.width(80.dp))
            }
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

/** Editor de letra: escribir, pegar o buscar en internet */
@Composable
fun LyricsEditor(song: Song, initial: String, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initial) }
    var message by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    FullScreenDialog(song.title, onDismiss, t("Guardar"), onConfirm = { LyricsStore.saveCustom(text, song.id); onDismiss() }) {
        Column(Modifier.fillMaxSize()) {
            BasicTextField(
                text, { text = it },
                textStyle = TextStyle(color = palette.primary, fontSize = 16.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)
            )
            Text(
                message ?: t("Puedes pegar letras con tiempos tipo [01:23.45] para que vayan sincronizadas. Si guardas la letra vacía, vuelve a usarse la que trae el archivo."),
                fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceAround) {
                TextButton(enabled = !searching, onClick = {
                    scope.launch {
                        searching = true
                        val found = LyricsStore.fetchOnline(song)
                        if (found != null) { text = found; message = t("Letra encontrada. Revísala y pulsa Guardar.") }
                        else message = t("No la he encontrado en internet.")
                        searching = false
                    }
                }) { Icon(Icons.Rounded.Search, null, tint = accent); Spacer(Modifier.width(4.dp)); Text(t("Buscar"), color = accent) }
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let { text = it }
                }) { Icon(Icons.Rounded.ContentPaste, null, tint = accent); Spacer(Modifier.width(4.dp)); Text(t("Pegar"), color = accent) }
                TextButton(onClick = { text = "" }) { Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFF3B30)); Spacer(Modifier.width(4.dp)); Text(t("Vaciar"), color = Color(0xFFFF3B30)) }
            }
        }
    }
}

/**
 * Sincronizar la letra mientras suena: cada verso con su momento de la canción.
 * Pulsa «Marcar» justo cuando empieza el verso seleccionado; pasa solo al siguiente.
 */
@Composable
fun LyricsSyncEditor(song: Song, text: String, onDismiss: () -> Unit) {
    val player = App.player
    val palette = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val lines = remember {
        val synced = LyricsStore.parseLRC(text)
        val list = synced?.map { (it.time as Double?) to it.text }
            ?: LyricsStore.plainText(text).lines().map { it.trim() }.filter { it.isNotEmpty() }.map { (null as Double?) to it }
        mutableStateListOf<Pair<Double?, String>>().apply { addAll(list) }
    }
    var selected by remember { mutableIntStateOf(lines.indexOfFirst { it.first == null }.coerceAtLeast(0)) }
    val isThisSong = player.current?.id == song.id
    val state = rememberLazyListState()
    LaunchedEffect(selected) { if (lines.isNotEmpty()) state.animateScrollToItem(selected, -state.layoutInfo.viewportSize.height / 3) }

    fun stamp(i: Int) {
        if (i !in lines.indices) return
        lines[i] = maxOf(0.0, player.currentTime - 0.15) to lines[i].second
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (i + 1 < lines.size) selected = i + 1
    }
    fun format(t: Double): String { val m = (t / 60).toInt(); return String.format("%d:%05.2f", m, t - m * 60) }

    FullScreenDialog(song.title, onDismiss, t("Guardar"), confirmEnabled = lines.any { it.first != null }, onConfirm = {
        LyricsStore.saveCustom(LyricsStore.makeLRC(lines.toList()), song.id)
        onDismiss()
    }) {
        Column(Modifier.fillMaxSize()) {
            if (!isThisSong) Text(t("Pon esta canción para sincronizar la letra."), color = Color(0xFFFF9500), fontSize = 13.sp, modifier = Modifier.padding(8.dp).align(Alignment.CenterHorizontally))
            LazyColumn(Modifier.weight(1f), state = state) {
                items(lines.size) { i ->
                    val (time, line) = lines[i]
                    Row(
                        Modifier.fillMaxWidth().background(if (i == selected) accent.copy(alpha = 0.15f) else Color.Transparent).padding(vertical = 4.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier.width(72.dp).clickable(enabled = isThisSong) { stamp(i) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Timer, null, tint = if (time == null) palette.secondary else accent)
                            Text(time?.let { format(it) } ?: "--:--", fontSize = 12.sp, color = if (time == null) palette.secondary else accent)
                        }
                        Text(line.ifEmpty { "♪" }, fontSize = 16.sp, color = palette.primary, modifier = Modifier.weight(1f).clickable { selected = i }.padding(vertical = 8.dp))
                        if (time != null) IconButton(enabled = isThisSong, onClick = { player.seek(maxOf(0.0, time - 1)) }) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Column(Modifier.background(palette.card).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF2C2C2E)).padding(horizontal = 8.dp)) {
                    ScrubBar(player.currentTime, player.duration) { if (isThisSong) player.seek(it) }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(enabled = isThisSong, onClick = { player.togglePlayPause() }) {
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = accent)
                    }
                    IconButton(enabled = isThisSong, onClick = { player.seek(maxOf(0.0, player.currentTime - 3)) }) { Icon(Icons.Rounded.Replay5, null, tint = accent) }
                    IconButton(enabled = isThisSong, onClick = { player.seek(player.currentTime + 3) }) { Icon(Icons.Rounded.Forward5, null, tint = accent) }
                    Text(format(player.currentTime), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), color = palette.primary)
                    AccentPill(t("Marcar"), Icons.Rounded.Timer) { if (isThisSong && lines.isNotEmpty()) stamp(selected) }
                }
            }
        }
    }
}
