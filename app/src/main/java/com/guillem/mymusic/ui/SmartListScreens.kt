package com.guillem.mymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.SmartField
import com.guillem.mymusic.data.SmartList
import com.guillem.mymusic.data.SmartOp
import com.guillem.mymusic.data.SmartRule
import com.guillem.mymusic.data.SmartSort
import com.guillem.mymusic.data.songsFor
import com.guillem.mymusic.t
import com.guillem.mymusic.tf

/** Canciones de una lista inteligente (se recalcula sola) */
@Composable
fun SmartListScreen(id: String) {
    val library = App.library
    val stats = App.stats
    val list = library.smartLists.firstOrNull { it.id == id }
    var editing by remember { mutableStateOf<SmartList?>(null) }
    if (list == null) {
        ScreenFrame(t("Lista borrada"), false) { EmptyState(t("Lista borrada")) }
        return
    }
    val songs = library.songsFor(list, stats.playCounts(), stats.lastPlayedDates())
    Box(Modifier.fillMaxSize()) {
        SongListScreen(list.name, songs, t("Ninguna canción cumple las reglas."))
        TextButton(onClick = { editing = list }, modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) {
            Text(t("Editar"), color = accent)
        }
    }
    editing?.let { SmartListEditor(it) { editing = null } }
}

/** Crear o editar una lista inteligente */
@Composable
fun SmartListEditor(initial: SmartList, onDismiss: () -> Unit) {
    val library = App.library
    val stats = App.stats
    val palette = LocalPalette.current
    var list by remember { mutableStateOf(initial) }
    val preview = library.songsFor(list, stats.playCounts(), stats.lastPlayedDates()).size
    val isNew = library.smartLists.none { it.id == list.id }

    FullScreenDialog(if (isNew) t("Nueva lista inteligente") else t("Editar lista"), onDismiss, t("Guardar"), onConfirm = {
        library.saveSmartList(if (list.name.isBlank()) list.copy(name = t("Lista inteligente")) else list)
        onDismiss()
    }) {
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped)) {
            item {
                Group {
                    Box(Modifier.padding(16.dp)) {
                        if (list.name.isEmpty()) Text(t("Nombre"), color = palette.tertiary, fontSize = 16.sp)
                        BasicTextField(list.name, { list = list.copy(name = it) }, singleLine = true,
                            textStyle = TextStyle(color = palette.primary, fontSize = 16.sp), cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth())
                    }
                    RowDivider()
                    Column(Modifier.padding(16.dp)) {
                        Text(t("Incluir canciones que cumplan"), fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Segmented(listOf(true to t("Todas las reglas"), false to t("Alguna regla")), list.matchAll) { list = list.copy(matchAll = it) }
                    }
                }
            }
            item {
                Group(t("Reglas"), t("Ejemplos: Género contiene «rap» · Año menos de 2015 · Escuchas menos de 3 · Escuchada hace más de 60 días.")) {
                    list.rules.forEachIndexed { i, rule ->
                        if (i > 0) RowDivider()
                        RuleEditor(rule, onChange = { r -> list = list.copy(rules = list.rules.map { if (it.id == r.id) r else it }) },
                            onDelete = { list = list.copy(rules = list.rules.filter { it.id != rule.id }) })
                    }
                    if (list.rules.isNotEmpty()) RowDivider()
                    SettingRow(t("Añadir regla"), titleColor = accent, onClick = { list = list.copy(rules = list.rules + SmartRule()) })
                }
            }
            item {
                Group(footer = tf("Ahora mismo cumplen las reglas %lld canciones.", preview)) {
                    ChoiceRow(t("Ordenar por"), SmartSort.entries.map { it to it.label }, list.sort) { list = list.copy(sort = it) }
                    RowDivider()
                    ToggleRow(t("Limitar número de canciones"), list.limit != null) { list = list.copy(limit = if (it) 50 else null) }
                    list.limit?.let { limit ->
                        RowDivider()
                        SettingRow(tf("%lld canciones", limit)) {
                            TextButton(onClick = { list = list.copy(limit = maxOf(5, limit - 5)) }) { Text("−", fontSize = 20.sp, color = accent) }
                            TextButton(onClick = { list = list.copy(limit = minOf(2000, limit + 5)) }) { Text("+", fontSize = 20.sp, color = accent) }
                        }
                    }
                }
            }
            if (!isNew) item {
                Group {
                    SettingRow(t("Borrar lista"), titleColor = Color(0xFFFF3B30), onClick = { library.deleteSmartList(list.id); onDismiss() })
                }
            }
        }
    }
}

@Composable
private fun RuleEditor(rule: SmartRule, onChange: (SmartRule) -> Unit, onDelete: () -> Unit) {
    val palette = LocalPalette.current
    var fieldMenu by remember { mutableStateOf(false) }
    var opMenu by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Row(Modifier.clickable { fieldMenu = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(rule.field.label, color = accent, fontSize = 16.sp)
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = accent)
                }
                DropdownMenu(fieldMenu, { fieldMenu = false }) {
                    for (f in SmartField.entries) MenuItem(f.label) {
                        fieldMenu = false
                        onChange(rule.copy(field = f, op = if (rule.op in f.operators) rule.op else f.operators.first()))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box {
                Row(Modifier.clickable { opMenu = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(opLabel(rule.field, rule.op), color = accent, fontSize = 16.sp)
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = accent)
                }
                DropdownMenu(opMenu, { opMenu = false }) {
                    for (op in rule.field.operators) MenuItem(opLabel(rule.field, op)) { opMenu = false; onChange(rule.copy(op = op)) }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, null, tint = palette.tertiary) }
        }
        if (rule.field.needsValue) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.fill).padding(10.dp)) {
            if (rule.value.isEmpty()) Text(if (rule.field.isNumeric) t("Número") else t("Texto"), color = palette.tertiary, fontSize = 16.sp)
            BasicTextField(rule.value, { onChange(rule.copy(value = it)) }, singleLine = true,
                textStyle = TextStyle(color = palette.primary, fontSize = 16.sp), cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(keyboardType = if (rule.field.isNumeric) KeyboardType.Number else KeyboardType.Text),
                modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun opLabel(field: SmartField, op: SmartOp): String =
    if (field == SmartField.favorite) (if (op == SmartOp.isOp) t("sí") else "no") else op.label
