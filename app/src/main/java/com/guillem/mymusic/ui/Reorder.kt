package com.guillem.mymusic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import com.guillem.mymusic.App
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.QueueMusic

/**
 * Ordenar una lista arrastrando el asa ≡: la fila sigue al dedo y las demás se apartan.
 * onMove recibe la clave de la fila que mueves y la de la fila con la que se cambia.
 */
class ReorderState(val listState: LazyListState, val onMove: (from: Any, to: Any) -> Unit) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    fun start(key: Any) {
        dragging = key
        offset = 0f
    }

    fun drag(dy: Float) {
        val key = dragging ?: return
        offset += dy
        val items = listState.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == key } ?: return
        val center = me.offset + offset + me.size / 2f
        val target = items.firstOrNull {
            it.key != key && it.contentType == "reorder" && center > it.offset && center < it.offset + it.size
        } ?: return
        onMove(key, target.key)
        // La fila ha cambiado de sitio: se corrige para que siga bajo el dedo
        offset -= (target.offset - me.offset)
    }

    fun end() {
        dragging = null
        offset = 0f
    }

    @OptIn(ExperimentalFoundationApi::class)
    fun itemModifier(key: Any): Modifier =
        if (dragging == key) Modifier
            .zIndex(1f)
            .graphicsLayer { translationY = offset }
            .shadow(8.dp)
        else Modifier

    /** Asa para arrastrar */
    fun handle(key: Any): Modifier = Modifier.pointerInput(key) {
        detectDragGestures(
            onDragStart = { start(key) },
            onDragEnd = { end() },
            onDragCancel = { end() },
            onDrag = { change, amount -> change.consume(); drag(amount.y) }
        )
    }
}

/** Selector múltiple de canciones. Para una playlist, sus canciones salen ya marcadas: puedes quitar y añadir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(title: String, actionTitle: String, playlistID: String? = null, onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    val initial = remember(playlistID) { playlistID?.let { id -> library.playlists.firstOrNull { it.id == id }?.songIDs?.toSet() } ?: emptySet() }
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    val added = selected - initial
    val removed = initial - selected
    val hasChanges = added.isNotEmpty() || removed.isNotEmpty()
    val saveTitle = if (playlistID == null) { if (selected.isEmpty()) actionTitle else "$actionTitle (${selected.size})" }
    else when {
        added.isEmpty() && removed.isEmpty() -> t("Sin cambios")
        removed.isEmpty() -> if (added.size == 1) t("Añadir 1 canción") else tf("Añadir %lld canciones", added.size)
        added.isEmpty() -> if (removed.size == 1) t("Quitar 1 canción") else tf("Quitar %lld canciones", removed.size)
        else -> tf("Guardar (+%lld / −%lld)", added.size, removed.size)
    }
    val canSave = if (playlistID == null) selected.isNotEmpty() else hasChanges
    fun save() {
        if (playlistID != null) {
            if (removed.isNotEmpty()) library.remove(removed.toList(), playlistID)
            val ordered = library.songs.filter { it.id in added }.map { it.id }
            if (ordered.isNotEmpty()) library.add(ordered, playlistID)
        } else onPick(library.songs.filter { it.id in selected }.map { it.id })
        onDismiss()
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = { if (hasChanges) confirmDiscard = true else onDismiss() }, sheetState = sheet) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = { if (hasChanges) confirmDiscard = true else onDismiss() }) {
                Icon(androidx.compose.material.icons.Icons.Rounded.Close, t("Cerrar"), tint = accent)
            }
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp))
        }
        // El buscador siempre a mano arriba
        SearchField(query, { query = it }, t("Buscar"))
        val list = library.search(query)
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(list.size, key = { list[it].id }) { i ->
                val s = list[i]
                val on = s.id in selected
                SongRow(s, { selected = if (on) selected - s.id else selected + s.id }, showMenu = false, trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (on && s.id in initial) Text(t("En la lista"), fontSize = 11.sp, color = palette.secondary)
                        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (on) accent else palette.tertiary, modifier = Modifier.padding(start = 8.dp))
                    }
                })
            }
        }
        // Botón grande abajo: siempre a mano, también mientras buscas
        androidx.compose.material3.Button(
            onClick = { save() }, enabled = canSave,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent, contentColor = onColor(accent)),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding().height(52.dp)
        ) { Text(saveTitle, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
    }
    if (confirmDiscard) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text(t("Tienes cambios sin guardar")) },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; save() }) { Text(saveTitle, color = accent) } },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text(t("Descartar los cambios"), color = androidx.compose.ui.graphics.Color(0xFFFF3B30)) }
                TextButton(onClick = { confirmDiscard = false; scope.launch { runCatching { sheet.show() } } }) { Text(t("Seguir eligiendo"), color = accent) }
            }
        }
    )
}

/** Crear (o nombrar) algo con un campo de nombre grande y legible */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPlaylistSheet(
    title: String = t("Nueva playlist"),
    placeholder: String = t("Nombre de la playlist"),
    icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
    buttonTitle: String = t("Crear"),
    initialName: String = "",
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    val palette = LocalPalette.current
    var name by remember { mutableStateOf(initialName) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    fun create() { onCreate(name); onDismiss() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Icon(icon, null, tint = accent, modifier = Modifier.padding(top = 20.dp, bottom = 20.dp).height(54.dp).fillMaxWidth())
            androidx.compose.foundation.text.BasicTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = palette.primary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { create() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                decorationBox = { inner ->
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().background(palette.fill, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(vertical = 14.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (name.isEmpty()) Text(placeholder, color = palette.tertiary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        inner()
                    }
                }
            )
            androidx.compose.material3.Button(
                onClick = { create() },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent, contentColor = onColor(accent)),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 24.dp).height(50.dp)
            ) { Text(buttonTitle, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { focus.requestFocus() } }
}

/** Columna corta (no perezosa) que se ordena arrastrando el asa ≡ */
@Composable
fun DragColumn(keys: List<String>, onMove: (from: Int, to: Int) -> Unit, row: @Composable (key: String, handle: Modifier) -> Unit) {
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(1f) }
    val current by androidx.compose.runtime.rememberUpdatedState(keys)
    androidx.compose.foundation.layout.Column {
        for (key in keys) {
            androidx.compose.runtime.key(key) {
                val me = dragging == key
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .onSizeChanged { if (it.height > 0) rowHeight = it.height.toFloat() }
                        .zIndex(if (me) 1f else 0f)
                        .graphicsLayer { translationY = if (me) offset else 0f }
                        .then(if (me) Modifier.shadow(8.dp) else Modifier)
                ) {
                    row(key, Modifier.pointerInput(key) {
                        detectDragGestures(
                            onDragStart = { dragging = key; offset = 0f },
                            onDragEnd = { dragging = null; offset = 0f },
                            onDragCancel = { dragging = null; offset = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                offset += amount.y
                                val i = current.indexOf(key)
                                if (offset > rowHeight / 2 && i < current.lastIndex) { onMove(i, i + 1); offset -= rowHeight }
                                else if (offset < -rowHeight / 2 && i > 0) { onMove(i, i - 1); offset += rowHeight }
                            }
                        )
                    })
                }
            }
        }
    }
}

/** Abre el selector de archivos para importar playlists .m3u / .m3u8 (por ejemplo, de Musicolet) */
@Composable
fun rememberM3UImporter(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) com.guillem.mymusic.App.scope.launch {
            val r = com.guillem.mymusic.data.M3UImport.import(context, uris)
            android.widget.Toast.makeText(context, com.guillem.mymusic.data.M3UImport.summary(r), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    return { launcher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream", "*/*")) }
}
