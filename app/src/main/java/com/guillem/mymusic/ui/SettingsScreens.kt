package com.guillem.mymusic.ui

import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Block
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.guillem.mymusic.App
import com.guillem.mymusic.L
import com.guillem.mymusic.data.AccentChoice
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.ArtistSplitter
import com.guillem.mymusic.data.ArtworkTapAction
import com.guillem.mymusic.data.LibraryItem
import com.guillem.mymusic.data.Paths
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch

@Composable
private fun SettingsList(title: String, isRoot: Boolean, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val palette = LocalPalette.current
    ScreenFrame(title, isRoot) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp), content = content)
    }
}

@Composable
fun SettingsScreen() {
    val library = App.library
    val stats = App.stats
    val settings = App.settings
    val router = LocalRouter.current
    val tab = LocalTab.current
    var languagePicker by remember { mutableStateOf(false) }
    val access = rememberMusicAccess()
    var confirmCopies by remember { mutableStateOf(false) }

    SettingsList(t("Ajustes"), true) {
        item {
            Group(t("Apariencia"), t("Pestañas, apartados de Biblioteca, barra, gestos, buscador, letras y colores.")) {
                ThemeRow()
                RowDivider(58.dp)
                SettingRow(t("Personalización"), Icons.Rounded.Brush, settings.accent.color, onClick = { router.push(tab, Screen.Customize) })
                RowDivider(58.dp)
                SettingRow(t("Idioma"), Icons.Rounded.Language, Color(0xFF007AFF), value = L.languageName(L.chosen), onClick = { languagePicker = true })
            }
        }
        item {
            Group(t("Sonido")) {
                SettingRow(t("Reproducción"), Icons.Rounded.PlayCircle, Color(0xFFFF2D55), onClick = { router.push(tab, Screen.PlaybackSettings) })
            }
        }
        item {
            Group(t("Música"), t("Excluir: audios que no quieres ver (notas de voz, pruebas…). Internet: letras, años y carátulas que falten, solo cuando tú lo pidas.")) {
                SettingRow(t("Álbumes, singles y artistas"), Icons.Rounded.LibraryMusic, Color(0xFF30B0C7), onClick = { router.push(tab, Screen.LibrarySettings) })
                RowDivider(58.dp)
                SettingRow(t("Completar con internet"), Icons.Rounded.CloudDownload, Color(0xFF007AFF), onClick = { router.push(tab, Screen.CompleteData) })
                RowDivider(58.dp)
                SettingRow(t("Calidad de canciones y carátulas"), Icons.Rounded.Stars, Color(0xFF34C759), onClick = { router.push(tab, Screen.Quality) })
                RowDivider(58.dp)
                SettingRow(t("Frecuencia de las canciones"), Icons.Rounded.GraphicEq, Color(0xFFFF9500), onClick = { router.push(tab, Screen.SampleRates) })
                RowDivider(58.dp)
                SettingRow(t("Excluir"), Icons.Rounded.VisibilityOff, Color(0xFF8E8E93), value = if (library.excluded.isEmpty()) null else "${library.excluded.size}", onClick = { router.push(tab, Screen.Excluded) })
            }
        }
        item {
            // Guardar la letra también dentro de cada canción (MP3 y M4A)
            val context = androidx.compose.ui.platform.LocalContext.current
            var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            var result by remember { mutableStateOf<String?>(null) }
            Group(t("Letras"), t("Así la letra va con la canción si la pasas a otra app (como Musicolet) o a otro móvil. Funciona con MP3 y M4A.")) {
                ToggleRow(t("Guardar la letra dentro del archivo"), settings.embedLyrics) { settings.chooseEmbedLyrics(it) }
                RowDivider()
                val p = progress
                if (p != null) Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tf("Guardando… %lld de %lld", p.first, p.second), fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else SettingRow(t("Guardar ahora todas las letras en sus archivos"), titleColor = accent, onClick = {
                    App.scope.launch {
                        result = null
                        val songs = library.songs
                        val total = songs.count { com.guillem.mymusic.data.LyricsStore.hasCustom(it.id) }
                        progress = 0 to total
                        val done = com.guillem.mymusic.data.EmbeddedLyricsWriter.writeAll(context, songs) { a, b -> progress = a to b }
                        progress = null
                        result = tf("Guardadas %lld de %lld letras.", done, total)
                    }
                })
                result?.let { Text(it, fontSize = 13.sp, color = LocalPalette.current.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            }
        }
        item {
            Group(t("Biblioteca"), t("Una canción cuenta como escuchada cuando oyes al menos la mitad (o 4 minutos si es muy larga).")) {
                SettingRow(t("Canciones"), value = "${library.songs.size}")
                RowDivider()
                SettingRow(t("Escuchas registradas"), value = "${stats.events.size}")
                RowDivider()
                SettingRow(t("Buscar música en el móvil"), titleColor = accent, onClick = access)
                RowDivider()
                SettingRow(t("Carpetas"), value = "${library.deviceFolders.count { !library.isFolderHidden(it.first) }}/${library.deviceFolders.size}", onClick = { router.push(tab, Screen.Folders) })
                RowDivider()
                SettingRow(
                    if (library.isScanning) t("Leyendo canciones…") else t("Volver a leer las etiquetas de todas las canciones"),
                    titleColor = if (library.isScanning) null else accent,
                    onClick = if (library.isScanning) null else ({ App.scope.launch { library.rescan(force = true); App.player.updateLibrary(library.songs) }; Unit }),
                ) { if (library.isScanning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
            }
        }
        if (library.copies.isNotEmpty()) item {
            Group(t("Espacio"), t("Versiones anteriores copiaban las canciones al importarlas. Estas copias ya están en tu móvil: al borrarlas se queda todo (playlists, favoritas, escuchas, letras y carátulas) en la canción original.")) {
                SettingRow(
                    tf("Borrar %lld copias (%@)", library.copies.size, android.text.format.Formatter.formatShortFileSize(LocalContext.current, library.copiesBytes)),
                    titleColor = Color(0xFFFF3B30), onClick = { confirmCopies = true }
                )
            }
        }
        item {
            Text(
                t("Carpeta de música") + ":\nAndroid/data/com.guillem.mymusic/files/My Music",
                fontSize = 13.sp, color = LocalPalette.current.secondary, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 16.dp)
            )
        }
    }

    if (confirmCopies) CopiesDialog { confirmCopies = false }
    if (languagePicker) AlertDialog(
        onDismissRequest = { languagePicker = false },
        title = { Text(t("Idioma")) },
        text = {
            Column {
                for (code in L.languages) {
                    Row(
                        Modifier.fillMaxWidth().clickable { L.choose(code); languagePicker = false }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(L.languageName(code), modifier = Modifier.weight(1f), fontSize = 16.sp)
                        if (code == L.chosen) Icon(Icons.Rounded.Check, null, tint = accent)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { languagePicker = false }) { Text(t("Cerrar")) } },
    )
}

/** Ajustes › Personalización: pestañas, barra, gestos, reproductor y aspecto */
@Composable
fun CustomizeScreen() {
    val settings = App.settings
    val prefs = settings.prefs
    val palette = LocalPalette.current
    var locked by remember { mutableStateOf<LibraryItem?>(null) }
    val listState = rememberLazyListState()
    val order = prefs.tabOrder + AppTab.entries.filter { it !in prefs.tabOrder }
    val reorder = remember { ReorderState(listState) { from, to ->
        val cur = App.settings.prefs.let { p -> p.tabOrder + AppTab.entries.filter { it !in p.tabOrder } }
        val f = cur.indexOfFirst { "tab:${it.name}" == from }
        val tt = cur.indexOfFirst { "tab:${it.name}" == to }
        if (f >= 0 && tt >= 0) App.settings.moveTab(f, tt)
    } }
    fun checkLocked(item: LibraryItem?) { if (item != null && App.settings.prefs.isUnreachable(item)) locked = item }

    ScreenFrame(t("Personalización"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), state = listState, contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            // Diseño completo de la interfaz y diseños guardados
            item(key = "styles") { Column { StylePicker() } }
            item { SectionHeader(t("Pestañas")) }
            items(order.size, key = { "tab:${order[it].name}" }, contentType = { "reorder" }) { i ->
                val tab = order[i]
                val key = "tab:${tab.name}"
                Box(reorder.itemModifier(key).padding(horizontal = 16.dp).background(palette.card)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(tabIcon(tab), null, tint = accent, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(tab.title, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (tab == AppTab.settings) Text(t("Siempre"), fontSize = 13.sp, color = palette.secondary)
                        else Switch(
                            checked = tab !in prefs.hiddenTabs,
                            onCheckedChange = { v -> settings.setTab(tab, v); checkLocked(LibraryItem.entries.firstOrNull { it.tab == tab }) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent)
                        )
                        Icon(Icons.Rounded.DragHandle, null, tint = palette.tertiary, modifier = Modifier.size(44.dp).padding(10.dp).then(reorder.handle(key)))
                    }
                }
            }
            item {
                Text(t("Activa las que quieras ver y arrastra ☰ para cambiar el orden. Con menos pestañas, los iconos son más grandes."),
                    fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp))
            }
            item {
                Group(t("Apartados dentro de Biblioteca"), t("Por ejemplo, si ya tienes Álbumes en la barra, puedes quitarlo de Biblioteca para no tenerlo repetido.")) {
                    LibraryItem.entries.forEachIndexed { i, item ->
                        if (i > 0) RowDivider()
                        ToggleRow(item.label, prefs.showsInLibrary(item)) { v -> settings.setLibrary(item, v); checkLocked(item) }
                    }
                }
            }
            item {
                Group(t("Barra de pestañas")) {
                    Box(Modifier.padding(12.dp)) {
                        Segmented(listOf(false to t("Abajo"), true to t("Arriba")), prefs.tabBarAtTop) { v -> settings.update { it.copy(tabBarAtTop = v) } }
                    }
                    RowDivider()
                    ToggleRow(t("Mostrar los nombres"), prefs.showTabLabels) { v -> settings.update { it.copy(showTabLabels = v) } }
                }
            }
            item {
                Group(footer = t("El nombre de cada apartado (Álbumes, Biblioteca, Buscar, Ajustes) sale grande arriba a la izquierda y se hace pequeño al bajar. Desactivado, sale siempre pequeño y centrado, y cabe más contenido.")) {
                    ToggleRow(t("Títulos grandes"), prefs.largeTitles) { v -> settings.update { it.copy(largeTitles = v) } }
                }
            }
            item {
                Group(t("Gestos"), t("Hacia abajo vuelve a la pantalla anterior del mismo apartado (por ejemplo, de un álbum a todos los álbumes). Funciona estando arriba del todo de la lista.")) {
                    ToggleRow(t("Deslizar a los lados para cambiar de apartado"), prefs.swipeChangesTab) { v -> settings.update { it.copy(swipeChangesTab = v) } }
                    RowDivider()
                    ToggleRow(t("Deslizar hacia abajo para volver atrás"), prefs.swipeDownGoesBack) { v -> settings.update { it.copy(swipeDownGoesBack = v) } }
                }
            }
            item {
                Group(t("Reproductor")) {
                    ToggleRow(t("Fondo del color de la carátula"), prefs.tintedPlayer) { v -> settings.update { it.copy(tintedPlayer = v) } }
                    RowDivider()
                    ChoiceRow(t("Al tocar la carátula"), ArtworkTapAction.entries.map { it to it.label }, prefs.artworkTap) { v -> settings.update { it.copy(artworkTap = v) } }
                    RowDivider()
                    ToggleRow(t("Mini reproductor"), prefs.showMiniPlayer) { v -> settings.update { it.copy(showMiniPlayer = v) } }
                    RowDivider()
                    ToggleRow(t("Tiempo que queda a la izquierda"), settings.timeRightOnLeft) { settings.chooseTimeRightOnLeft(it) }
                }
            }
            item {
                Group(t("Barra de búsqueda"), t("Elige en cada sitio si quieres buscador y si va arriba o abajo. Siempre se queda fijo, aunque bajes por la lista.")) {
                    SearchPlace.entries.forEachIndexed { i, place ->
                        if (i > 0) RowDivider()
                        val value = if (!prefs.searchShown(place)) 0 else if (prefs.searchAtBottom(place)) 2 else 1
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(place.label, fontSize = 16.sp)
                            Spacer(Modifier.height(6.dp))
                            Segmented(listOf(0 to t("No"), 1 to t("Arriba"), 2 to t("Abajo")), value) { v ->
                                settings.update { p ->
                                    p.copy(
                                        searchHidden = p.searchHidden.filter { it != place.name } + if (v == 0) listOf(place.name) else emptyList(),
                                        searchBottom = if (v == 0) p.searchBottom else p.searchBottom + (place.name to (v == 2)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                Group(t("Tema")) { ThemeRow() }
            }
            item {
                Group(t("Letras")) {
                    Box(Modifier.padding(16.dp)) { LyricsAppearanceControls() }
                }
            }
            item {
                Group(t("Aspecto")) {
                    Column(Modifier.padding(16.dp)) {
                        Text(t("Color"), fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        // 17 colores en cuadrícula
                        AccentChoice.entries.chunked(6).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                for (c in row) {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(c.color).clickable { settings.chooseAccent(c) },
                                            contentAlignment = Alignment.Center
                                        ) { if (settings.accent == c) Icon(Icons.Rounded.Check, null, tint = onColor(c.color), modifier = Modifier.size(18.dp)) }
                                    }
                                }
                                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Text(settings.accent.label, fontSize = 13.sp, color = palette.secondary)
                    }
                    RowDivider()
                    // Color del fondo de toda la app
                    Column(Modifier.padding(16.dp)) {
                        Text(t("Fondo"), fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        val options: List<AccentChoice?> = listOf(null) + AccentChoice.entries
                        options.chunked(6).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                for (c in row) {
                                    val selected = prefs.backgroundChoice == c
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        if (c == null) Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(Color.Gray.copy(alpha = 0.25f))
                                                .border(1.5.dp, palette.secondary, CircleShape).clickable { settings.update { it.copy(backgroundTint = null) } },
                                            contentAlignment = Alignment.Center
                                        ) { Icon(if (selected) Icons.Rounded.Check else Icons.Rounded.Block, null, tint = if (selected) palette.primary else palette.secondary, modifier = Modifier.size(18.dp)) }
                                        else Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(c.color, Color.Black, 0.45f))
                                                .clickable { settings.update { it.copy(backgroundTint = c.name) } },
                                            contentAlignment = Alignment.Center
                                        ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                                    }
                                }
                                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    RowDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(t("Barra para bajar rápido en Álbumes"), fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Segmented(listOf(false to t("Derecha"), true to t("Izquierda")), settings.scrollerOnLeft) { settings.chooseScrollerOnLeft(it) }
                    }
                    RowDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(t("Columnas de álbumes"), fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Segmented(listOf(2 to "2", 3 to "3", 4 to "4"), prefs.albumColumns) { v -> settings.update { it.copy(albumColumns = v) } }
                    }
                }
            }
            item {
                Group {
                    SettingRow(t("Volver al diseño original"), titleColor = Color(0xFFFF3B30), onClick = { settings.reset(); settings.applySkin(com.guillem.mymusic.data.Skin.original) })
                }
            }
        }
    }

    locked?.let { item ->
        AlertDialog(
            onDismissRequest = { locked = null },
            title = { Text(tf("No podrás entrar en %@", item.label)) },
            text = { Text(t("No está en la barra de pestañas ni dentro de Biblioteca. Para volver a verlo, activa alguna de las dos opciones aquí en Personalización.")) },
            confirmButton = { TextButton(onClick = { settings.setLibrary(item, true); locked = null }) { Text(t("Mostrar en Biblioteca")) } },
            dismissButton = { TextButton(onClick = { locked = null }) { Text(t("Dejarlo cerrado")) } },
        )
    }
}

/** Ajustes › Álbumes, singles y artistas */
@Composable
fun LibrarySettingsScreen() {
    val library = App.library
    val settings = App.settings
    val prefs = settings.prefs
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var singlesDraft by remember { mutableStateOf(library.singlesName) }

    SettingsList(t("Álbumes, singles y artistas"), false) {
        item {
            Group(t("Singles"), t("Las canciones cuyo álbum se llama así no salen como un álbum más: tienen su propia casilla en Álbumes (si la activas) y su apartado en Biblioteca.")) {
                ToggleRow(t("Separar los singles de Álbumes"), library.hideSingles, Icons.Rounded.LibraryMusic, Color(0xFF30B0C7)) { library.changeHideSingles(it) }
                if (library.hideSingles) {
                    RowDivider()
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Nombre del álbum"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                        BasicTextField(
                            singlesDraft, { singlesDraft = it; library.changeSinglesName(it) }, singleLine = true,
                            textStyle = TextStyle(color = palette.secondary, fontSize = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.width(160.dp)
                        )
                    }
                    RowDivider()
                    ToggleRow(t("Casilla de Singles en Álbumes"), prefs.singlesInAlbums) { v -> settings.update { it.copy(singlesInAlbums = v) } }
                    if (prefs.singlesInAlbums) {
                        RowDivider()
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t("Posición"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Box(Modifier.width(200.dp)) {
                                Segmented(listOf(false to t("Al principio"), true to t("Al final")), prefs.singlesAtEnd) { v -> settings.update { it.copy(singlesAtEnd = v) } }
                            }
                        }
                    }
                }
            }
        }
        item {
            Group(t("Artistas"), t("Las colaboraciones («Bruno Mars, Anderson .Paak», «Ye feat. …») se separan en cada artista. Aquí pones los nombres que llevan coma o «&» y son un solo artista, como «Tyler, The Creator».")) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(t("Mostrar primero"), fontSize = 16.sp)
                    Spacer(Modifier.height(6.dp))
                    Segmented(listOf(true to t("Artistas de álbum"), false to t("Artistas")), settings.artistsAlbumFirst) { settings.chooseArtistsAlbumFirst(it) }
                }
                RowDivider()
                SettingRow(t("Nombres que no se separan"), Icons.Rounded.Group, Color(0xFF5856D6), value = "${library.artistExceptions.size}",
                    onClick = { router.push(tab, Screen.ArtistExceptions) })
            }
        }
    }
}

/** Lista editable de nombres de artista que no se deben separar */
@Composable
fun ArtistExceptionsScreen() {
    val library = App.library
    val palette = LocalPalette.current
    var newName by remember { mutableStateOf("") }
    fun add() {
        val name = newName.trim()
        if (name.isEmpty()) return
        if (library.artistExceptions.none { it.equals(name, true) }) library.updateArtistExceptions(listOf(name) + library.artistExceptions)
        newName = ""
    }
    SettingsList(t("No separar"), false) {
        item {
            Group(footer = t("Escríbelo tal cual aparece en las etiquetas. No importa si usas mayúsculas o minúsculas.")) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (newName.isEmpty()) Text(t("Ej.: Tyler, The Creator"), color = palette.tertiary, fontSize = 16.sp)
                        BasicTextField(newName, { newName = it }, singleLine = true, textStyle = TextStyle(color = palette.primary, fontSize = 16.sp),
                            cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(enabled = newName.isNotBlank(), onClick = { add() }) { Text(t("Añadir"), color = accent) }
                }
            }
        }
        item {
            Group {
                library.artistExceptions.forEachIndexed { i, name ->
                    if (i > 0) RowDivider()
                    SettingRow(name) {
                        TextButton(onClick = { library.updateArtistExceptions(library.artistExceptions.filter { it != name }) }) {
                            Text(t("Quitar"), color = Color(0xFFFF3B30))
                        }
                    }
                }
            }
        }
        item {
            Group {
                SettingRow(t("Restaurar la lista original"), titleColor = accent, onClick = { library.updateArtistExceptions(ArtistSplitter.defaultExceptions) })
            }
        }
    }
}

/** Ajustes › Excluir: audios que no quieres ver en la app (no se borran) */
@Composable
fun ExcludedScreen() {
    val library = App.library
    var picker by remember { mutableStateOf(false) }
    SettingsList(t("Excluir"), false) {
        item {
            Group(footer = t("Lo que ocultes no sale en ningún sitio de la app, pero no se borra. También puedes ocultar una canción desde su menú ⋯.")) {
                SettingRow(t("Ocultar canciones o audios"), Icons.Rounded.VisibilityOff, Color(0xFF8E8E93), onClick = { picker = true })
            }
        }
        val hidden = library.excludedSongs
        if (hidden.isNotEmpty()) {
            item { SectionHeader(tf("Ocultas (%lld)", hidden.size)) }
            items(hidden.size, key = { hidden[it].id }) { i ->
                Box(Modifier.background(LocalPalette.current.card)) {
                    SongRow(hidden[i], {}, showMenu = false, trailing = {
                        TextButton(onClick = { library.setExcluded(listOf(hidden[i].id), false) }) { Text(t("Mostrar"), color = accent) }
                    })
                }
            }
        }
    }
    if (picker) SongPickerSheet(t("Ocultar de la biblioteca"), t("Ocultar"), onDismiss = { picker = false }) { library.setExcluded(it, true) }
}

/** Confirmar el borrado de las copias que ya están en el móvil */
@Composable
fun CopiesDialog(onDismiss: () -> Unit) {
    val library = App.library
    val context = LocalContext.current
    var working by remember { mutableStateOf(false) }
    var freed by remember { mutableStateOf<Long?>(null) }
    val size = android.text.format.Formatter.formatShortFileSize(context, library.copiesBytes)
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(if (freed != null) t("Espacio liberado") else t("Liberar espacio")) },
        text = {
            Text(
                freed?.let { tf("Se han borrado las copias. Has recuperado %@.", android.text.format.Formatter.formatShortFileSize(context, it)) }
                    ?: tf("Hay %lld canciones copiadas dentro de la app que ya tienes en el móvil (%@). Se borran las copias y todo pasa a la canción original. No se borra ninguna canción tuya.", library.copies.size, size)
            )
        },
        confirmButton = {
            if (freed != null) TextButton(onClick = onDismiss) { Text(t("Hecho")) }
            else TextButton(enabled = !working, onClick = {
                working = true
                App.scope.launch { freed = library.removeCopies(); working = false }
            }) { Text(if (working) t("Borrando…") else t("Borrar copias"), color = Color(0xFFFF3B30)) }
        },
        dismissButton = { if (freed == null && !working) TextButton(onClick = onDismiss) { Text(t("Ahora no")) } },
    )
}

/** Ajustes › Carpetas: elegir de qué carpetas del móvil se lee música */
@Composable
fun FoldersScreen() {
    val library = App.library
    val palette = LocalPalette.current
    ScreenFrame(t("Carpetas"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item {
                Group(footer = t("La música se lee directamente de estas carpetas, sin copiarla. Las notas de voz y grabaciones están desactivadas al principio. Al quitar una carpeta no se borra nada.")) {
                    if (library.deviceFolders.isEmpty()) SettingRow(t("No he encontrado música en el móvil"))
                    library.deviceFolders.forEachIndexed { i, (folder, count) ->
                        if (i > 0) RowDivider()
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(folder.substringAfterLast('/').ifEmpty { "/" }, fontSize = 16.sp)
                                Text(folder.removePrefix("/storage/emulated/0") + " · " + tf("%lld canciones", count), fontSize = 12.sp, color = palette.secondary, maxLines = 2)
                            }
                            Switch(
                                checked = !library.isFolderHidden(folder),
                                onCheckedChange = { on -> library.setFolderHidden(folder, !on); rescanDevice() },
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}
