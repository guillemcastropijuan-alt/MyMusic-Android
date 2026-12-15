package com.guillem.mymusic.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.OnlineFiller
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.TagField
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch

/**
 * Editor de etiquetas para una canción o varias a la vez (un álbum entero, por ejemplo).
 * Los cambios se guardan en la app; el archivo de música no se toca.
 */
@Composable
fun TagEditorSheet(songs: List<Song>, onDismiss: () -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    val fields = if (songs.size == 1) TagField.entries else listOf(TagField.artist, TagField.albumArtist, TagField.album, TagField.discNumber, TagField.year, TagField.genre)
    val initial = remember { HashMap<TagField, String>() }
    val mixed = remember { HashSet<TagField>() }
    val values = remember {
        val map = mutableStateMapOf<TagField, String>()
        for (f in fields) {
            val distinct = songs.map { f.value(it) }.toSet()
            if (distinct.size == 1) initial[f] = distinct.first() else { initial[f] = ""; mixed.add(f) }
            map[f] = initial[f] ?: ""
        }
        map
    }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun save(resetAll: Boolean) {
        val changes = HashMap<TagField, String>()
        if (resetAll) TagField.entries.forEach { changes[it] = "" }
        else for (f in fields) if ((values[f] ?: "") != (initial[f] ?: "")) changes[f] = values[f] ?: ""
        if (changes.isEmpty()) { onDismiss(); return }
        saving = true
        scope.launch {
            library.updateTags(changes, songs.map { it.id })
            App.player.updateLibrary(library.songs)
            saving = false
            onDismiss()
        }
    }

    FullScreenDialog(t("Editar etiquetas"), onDismiss, if (saving) "…" else t("Guardar"), confirmEnabled = !saving, onConfirm = { save(false) }) {
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped)) {
            item {
                Group(
                    if (songs.size == 1) songs.first().title else tf("%lld canciones", songs.size),
                    if (songs.size == 1) t("Si dejas un campo vacío, vuelve a usarse lo que pone el archivo.")
                    else t("Solo se cambian los campos que toques. Los que pongan «Varios» se quedan como están en cada canción si no escribes nada.")
                ) {
                    fields.forEachIndexed { i, f ->
                        if (i > 0) RowDivider()
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(f.label, fontSize = 16.sp, modifier = Modifier.width(140.dp), color = palette.primary)
                            Box(Modifier.weight(1f)) {
                                if ((values[f] ?: "").isEmpty()) Text(if (f in mixed) t("Varios") else "—", color = palette.tertiary, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                                BasicTextField(
                                    values[f] ?: "", { values[f] = it }, singleLine = true,
                                    textStyle = TextStyle(color = palette.secondary, fontSize = 16.sp, textAlign = TextAlign.End),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(keyboardType = if (f.isNumber) KeyboardType.Number else KeyboardType.Text),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
            if (songs.any { library.hasTagEdits(it) }) item {
                Group {
                    SettingRow(t("Deshacer mis cambios y usar lo del archivo"), titleColor = Color(0xFFFF3B30), onClick = { save(true) })
                }
            }
        }
    }
}

/** Cambiar la carátula de una canción o de un álbum entero por una foto del móvil */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtworkEditorSheet(songs: List<Song>, onDismiss: () -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ids = songs.map { it.id }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val current = library.songsWithIDs(ids).firstOrNull() ?: songs.firstOrNull()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            working = true
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) library.setCustomArtwork(bytes, ids)
            App.player.updateLibrary(library.songs)
            working = false
            onDismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (songs.size == 1) t("Carátula de la canción") else t("Carátula del álbum"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Box(Modifier.size(200.dp).shadow(12.dp, RoundedCornerShape(16.dp))) { Artwork(current, Modifier.size(200.dp), 16.dp, level = 2) }
            Text(if (songs.size == 1) songs.first().title else tf("%lld canciones", songs.size), fontWeight = FontWeight.SemiBold)
            AccentPill(t("Elegir foto"), Icons.Rounded.Photo, Modifier.fillMaxWidth()) {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (library.hasCustomArtwork(ids)) SettingRow(t("Volver a la carátula original"), Icons.AutoMirrored.Rounded.Undo, Color(0xFF8E8E93), onClick = {
                scope.launch { working = true; library.removeCustomArtwork(ids); App.player.updateLibrary(library.songs); working = false; onDismiss() }
            })
            // Como con las letras: borra esta y busca otra distinta (nunca vuelve a poner la borrada)
            SettingRow(t("Borrar carátula y buscar otra"), Icons.Rounded.Delete, Color(0xFFFF3B30), onClick = {
                if (!working) scope.launch {
                    working = true
                    message = null
                    library.deleteArtwork(ids)
                    val found = OnlineFiller.findArtwork(library.songsWithIDs(ids).ifEmpty { songs }, library)
                    message = if (found) t("Carátula nueva puesta.") else t("No he encontrado otra en internet. Puedes elegir una foto.")
                    App.player.updateLibrary(library.songs)
                    working = false
                }
            })
            message?.let { Text(it, fontSize = 13.sp, color = palette.secondary, textAlign = TextAlign.Center) }
            if (working) CircularProgressIndicator()
        }
    }
}

/** Ajustes › Completar con internet: rellena letras, año, género, nº de pista y carátulas que falten */
@Composable
fun CompleteDataScreen() {
    val library = App.library
    val filler = OnlineFiller
    val palette = LocalPalette.current
    var missing by remember { mutableStateOf(OnlineFiller.Missing()) }
    LaunchedEffect(filler.isRunning, library.songs.size) { if (!filler.isRunning) missing = filler.missing(library.songs) }
    val o = filler.options

    @Composable
    fun row(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, count: Int, on: Boolean, set: (Boolean) -> Unit) {
        ToggleRow(title + "  ·  " + if (count == 0) t("Completo") else "$count", on, icon, color) { if (!filler.isRunning) set(it) }
    }

    ScreenFrame(t("Completar con internet"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item {
                Group(footer = t("Busca la foto de cada artista en Deezer cuando lo ves en Artistas (si hay internet). Si sale una equivocada, en la página del artista puedes elegir otra o quitarla.")) {
                    ToggleRow(t("Fotos de artistas"), com.guillem.mymusic.data.ArtistPhotoStore.autoDownload, Icons.Rounded.AccountCircle, Color(0xFF5856D6)) {
                        com.guillem.mymusic.data.ArtistPhotoStore.setAuto(it)
                    }
                }
            }
            item {
                Group(t("Qué buscar"), t("El número indica cuántas canciones no lo tienen. Solo se rellena lo que falta: nunca se cambia lo que ya tienes. Si algo sale mal, lo puedes corregir en «Editar etiquetas».")) {
                    row(t("Letras"), Icons.Rounded.FormatQuote, Color(0xFFFF2D55), missing.lyrics, o.lyrics) { filler.changeOptions(o.copy(lyrics = it)) }
                    RowDivider(58.dp)
                    row(t("Año"), Icons.Rounded.CalendarMonth, Color(0xFFFF9500), missing.year, o.year) { filler.changeOptions(o.copy(year = it)) }
                    RowDivider(58.dp)
                    row(t("Género"), Icons.Rounded.Piano, Color(0xFFAF52DE), missing.genre, o.genre) { filler.changeOptions(o.copy(genre = it)) }
                    RowDivider(58.dp)
                    row(t("Nº de pista"), Icons.Rounded.Numbers, Color(0xFF007AFF), missing.track, o.track) { filler.changeOptions(o.copy(track = it)) }
                    RowDivider(58.dp)
                    row(t("Carátula"), Icons.Rounded.Image, Color(0xFF34C759), missing.artwork, o.artwork) { filler.changeOptions(o.copy(artwork = it)) }
                }
            }
            item {
                Group(footer = t("Por defecto se saltan las canciones que ya se buscaron otra vez sin éxito, para que vaya más rápido.")) {
                    ToggleRow(t("Reintentar las no encontradas"), o.retryNotFound) { if (!filler.isRunning) filler.changeOptions(o.copy(retryNotFound = it)) }
                }
            }
            item {
                val footer = when {
                    filler.offline -> t("No hay conexión a internet. Prueba cuando estés conectado.")
                    filler.isRunning -> t("Deja la app abierta mientras busca. Con muchos álbumes puede tardar un rato (iTunes solo deja unas 20 consultas por minuto).")
                    filler.finished -> summary()
                    else -> t("Datos de iTunes y letras de LRCLIB: gratis, sin cuenta y sin anuncios. Sin internet la app funciona igual.")
                }
                Group(footer = footer) {
                    if (filler.isRunning) {
                        Column(Modifier.padding(16.dp)) {
                            LinearProgressIndicator(progress = { filler.done.toFloat() / maxOf(1, filler.total) }, modifier = Modifier.fillMaxWidth(), color = accent)
                            Spacer(Modifier.height(8.dp))
                            Row {
                                Text(filler.current, fontSize = 13.sp, color = palette.secondary, maxLines = 1, modifier = Modifier.weight(1f))
                                Text(tf("%lld de %lld", filler.done, filler.total), fontSize = 13.sp, color = palette.secondary)
                            }
                        }
                        RowDivider()
                        SettingRow(t("Detener"), titleColor = Color(0xFFFF3B30), onClick = { filler.stop() })
                    } else {
                        val any = o.lyrics || o.year || o.genre || o.track || o.artwork
                        SettingRow(t("Buscar ahora"), Icons.Rounded.CloudDownload, accent, titleColor = if (any) accent else palette.tertiary, onClick = { if (any) filler.start(library) })
                    }
                }
            }
        }
    }
}

private fun summary(): String {
    val r = OnlineFiller.results
    if (r.total == 0) return t("Terminado. No se ha encontrado nada nuevo.")
    val parts = buildList {
        if (r.lyrics > 0) add(tf("%lld letras", r.lyrics))
        if (r.year > 0) add(tf("%lld años", r.year))
        if (r.genre > 0) add(tf("%lld géneros", r.genre))
        if (r.track > 0) add(tf("%lld nº de pista", r.track))
        if (r.artwork > 0) add(tf("%lld carátulas", r.artwork))
    }
    return t("Terminado. Añadido: ") + parts.joinToString(", ") + "."
}
