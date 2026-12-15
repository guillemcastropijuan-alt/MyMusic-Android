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
import com.guillem.mymusic.App
import com.guillem.mymusic.t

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

/** Selector múltiple de canciones (para una playlist o para ocultar) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(title: String, actionTitle: String, onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val library = App.library
    val palette = LocalPalette.current
    var selected by remember { mutableStateOf(setOf<String>()) }
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss) { Text(t("Cancelar"), color = accent) }
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(enabled = selected.isNotEmpty(), onClick = {
                onPick(library.songs.filter { it.id in selected }.map { it.id })
                onDismiss()
            }) { Text(if (selected.isEmpty()) actionTitle else "$actionTitle (${selected.size})", color = if (selected.isEmpty()) palette.tertiary else accent, fontWeight = FontWeight.SemiBold) }
        }
        SearchField(query, { query = it }, t("Buscar"))
        val list = library.search(query)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(list.size, key = { list[it].id }) { i ->
                val s = list[i]
                val on = s.id in selected
                SongRow(s, { selected = if (on) selected - s.id else selected + s.id }, showMenu = false, trailing = {
                    Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (on) accent else palette.tertiary, modifier = Modifier.padding(start = 8.dp))
                })
            }
        }
    }
}
