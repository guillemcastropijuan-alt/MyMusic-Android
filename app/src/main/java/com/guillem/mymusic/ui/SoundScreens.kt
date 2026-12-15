package com.guillem.mymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.player.EQSettings
import com.guillem.mymusic.player.LoudnessStore
import com.guillem.mymusic.player.SampleRateStore
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlin.math.roundToInt

/** Botón del tema: como el móvil, claro u oscuro */
@Composable
fun ThemeRow() {
    val settings = App.settings
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Icons.Rounded.DarkMode, Color(0xFF1C1C1E), 29.dp)
        Spacer(Modifier.width(12.dp))
        Text(t("Modo oscuro"), fontSize = 16.sp, modifier = Modifier.weight(1f))
        Box(Modifier.width(210.dp)) {
            Segmented(listOf(0 to t("Automático"), 1 to t("Claro"), 2 to t("Oscuro")), settings.themeMode) { settings.chooseTheme(it) }
        }
    }
}

/** Ajustes › Reproducción: fundido, sin cortes, ecualizador, velocidad e igualar volumen */
@Composable
fun PlaybackSettingsScreen() {
    val player = App.player
    val library = App.library
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var speed by remember { mutableStateOf(false) }
    val fade = player.crossfadeSeconds

    ScreenFrame(t("Reproducción"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item {
                Group(t("Reproducción"), t("Fundido: cuando una canción está acabando, baja de volumen mientras empieza la siguiente. «Sin cortes» enlaza las canciones sin silencio (álbumes en directo, mezclas); solo funciona con el fundido desactivado.")) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(Icons.Rounded.SwapHoriz, Color(0xFFFF2D55), 29.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(t("Fundido entre canciones"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text(if (fade == 0f) t("Desactivado") else "${fade.toInt()} s", color = palette.secondary)
                        }
                        Slider(
                            value = fade, onValueChange = { player.setCrossfade(it.roundToInt().toFloat()) },
                            valueRange = 0f..12f, steps = 11,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                    }
                    RowDivider(58.dp)
                    Box(Modifier.alpha(if (fade == 0f) 1f else 0.4f)) {
                        ToggleRow(t("Sin cortes entre canciones"), player.gapless, Icons.Rounded.GraphicEq, Color(0xFF007AFF)) { player.changeGapless(it) }
                    }
                    RowDivider(58.dp)
                    SettingRow(
                        t("Ecualizador"), Icons.Rounded.Equalizer, Color(0xFFAF52DE),
                        value = if (player.eqSettings.enabled) t(player.eqSettings.preset) else t("Desactivado"),
                        onClick = { router.push(tab, Screen.Equalizer) }
                    )
                    RowDivider(58.dp)
                    SettingRow(t("Velocidad y tono"), Icons.Rounded.Speed, Color(0xFF5856D6), value = String.format("%.2f×", player.playbackRate), onClick = { speed = true })
                }
            }
            item {
                Group(t("Volumen"), t("Cada canción se mide una vez y se sube o baja para que todas suenen parecido. Si no mides la biblioteca entera, se va midiendo sola mientras escuchas.")) {
                    ToggleRow(t("Igualar volumen"), player.normalizeVolume, Icons.Rounded.VolumeUp, Color(0xFFFF9500)) { player.changeNormalizeVolume(it) }
                    if (player.normalizeVolume) {
                        RowDivider()
                        if (LoudnessStore.measuring) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(tf("Midiendo… %lld de %lld", LoudnessStore.done, library.songs.size), modifier = Modifier.weight(1f))
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                }
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(progress = { LoudnessStore.done.toFloat() / maxOf(1, library.songs.size) }, modifier = Modifier.fillMaxWidth(), color = accent)
                            }
                        } else SettingRow(t("Medir ya toda la biblioteca"), titleColor = accent, onClick = { LoudnessStore.analyzeAll(library.songs) })
                    }
                }
            }
            item {
                Group(t("Temporizador"), t("Los últimos 15 segundos la música se va apagando en vez de cortarse de golpe.")) {
                    ToggleRow(t("Bajar el volumen poco a poco al final"), player.sleepFadeOut) { player.changeSleepFadeOut(it) }
                }
            }
        }
    }
    if (speed) SpeedPitchSheet { speed = false }
}

/** Ecualizador de 10 bandas con preajustes */
@Composable
fun EqualizerScreen() {
    val player = App.player
    val palette = LocalPalette.current
    val labels = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val s = player.eqSettings

    ScreenFrame(t("Ecualizador"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item {
                Group {
                    ToggleRow(t("Activar ecualizador"), s.enabled) { player.changeEQ(s.copy(enabled = it)) }
                    RowDivider()
                    ChoiceRow(
                        t("Preajuste"),
                        EQSettings.presets.map { it.first to t(it.first) } + if (EQSettings.presets.none { it.first == s.preset }) listOf(s.preset to t(s.preset)) else emptyList(),
                        s.preset
                    ) { name ->
                        EQSettings.presets.firstOrNull { it.first == name }?.let { p -> player.changeEQ(s.copy(preset = name, gains = p.second, enabled = true)) }
                    }
                }
            }
            item {
                Group(t("Bandas (dB)")) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp).alpha(if (s.enabled) 1f else 0.4f)) {
                        for (i in 0 until 10) {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(String.format("%+.0f", s.gains[i]), fontSize = 11.sp, color = palette.secondary, maxLines = 1)
                                Spacer(Modifier.height(6.dp))
                                VerticalSlider(s.gains[i], -12f, 12f, Modifier.height(220.dp).fillMaxWidth()) { v ->
                                    val g = s.gains.toMutableList().also { it[i] = (v * 2).roundToInt() / 2f }
                                    player.changeEQ(s.copy(gains = g, preset = "Personalizado", enabled = true))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(labels[i], fontSize = 11.sp, color = palette.secondary, maxLines = 1)
                            }
                        }
                    }
                }
            }
            item {
                Group(footer = t("Si subes mucho las bandas y se oye distorsionado, baja un poco el preamplificador.")) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row {
                            Text(t("Preamplificador"), fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text(String.format("%+.1f dB", s.preamp), color = palette.secondary)
                        }
                        Slider(
                            value = s.preamp, onValueChange = { player.changeEQ(s.copy(preamp = (it * 2).roundToInt() / 2f)) },
                            valueRange = -12f..6f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                    }
                    RowDivider()
                    SettingRow(t("Poner todo a 0"), titleColor = accent, onClick = {
                        player.changeEQ(s.copy(gains = List(10) { 0f }, preamp = 0f, preset = "Plano"))
                    })
                }
            }
        }
    }
}

/** Deslizador vertical (arrastra arriba o abajo) */
@Composable
private fun VerticalSlider(value: Float, min: Float, max: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    val density = LocalDensity.current
    val brand = accent
    BoxWithConstraints(
        modifier
            .pointerInput(Unit) {
                detectTapGestures { o -> onChange(max - (o.y / size.height).coerceIn(0f, 1f) * (max - min)) }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    onChange(max - (change.position.y / size.height).coerceIn(0f, 1f) * (max - min))
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val h = maxHeight
        val fraction = (value - min) / (max - min)
        val knob = h * (1 - fraction)
        val zero = h * (1 - (0 - min) / (max - min))
        Box(Modifier.width(5.dp).fillMaxHeight().clip(CircleShape).background(Color.Gray.copy(alpha = 0.3f)))
        Box(Modifier.offset(y = minOf(knob, zero)).width(5.dp).height(if (knob > zero) knob - zero else zero - knob).background(brand))
        Box(Modifier.offset(y = knob - 11.dp).size(22.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** Ajustes › Frecuencia de las canciones: agrupa la biblioteca por 44,1 kHz, 48 kHz, etc. */
@Composable
fun SampleRateScreen() {
    val library = App.library
    val store = SampleRateStore
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    androidx.compose.runtime.LaunchedEffect(Unit) { store.scan(library.songs) }
    @Suppress("UNUSED_VARIABLE") val v = store.version
    val groups = library.songs.groupBy { store.rate(it) }.filterKeys { it != null }
        .map { it.key!! to it.value }.sortedByDescending { it.second.size }

    ScreenFrame(t("Frecuencia de las canciones"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            if (store.isScanning) item {
                Group {
                    Column(Modifier.padding(16.dp)) {
                        LinearProgressIndicator(progress = { store.done.toFloat() / maxOf(1, store.total) }, modifier = Modifier.fillMaxWidth(), color = accent)
                        Spacer(Modifier.height(6.dp))
                        Text(tf("Mirando canciones… %lld de %lld", store.done, store.total), fontSize = 13.sp, color = palette.secondary)
                    }
                }
            }
            item {
                Group(footer = store.footer) {
                    groups.forEachIndexed { i, (rate, songs) ->
                        if (i > 0) RowDivider()
                        SettingRow(SampleRateStore.label(rate), value = "${songs.size}", onClick = { router.push(tab, Screen.SampleRateSongs(rate)) }) {
                            if (rate != 44_100) Text(
                                t("poco habitual"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFFFF9500),
                                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFF9500).copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SampleRateSongsScreen(rate: Int) {
    val songs = App.library.songs.filter { SampleRateStore.rate(it) == rate }.sortedWith { a, b -> com.guillem.mymusic.data.Text.compare(a.title, b.title) }
    SongListScreen(SampleRateStore.label(rate), songs)
}
