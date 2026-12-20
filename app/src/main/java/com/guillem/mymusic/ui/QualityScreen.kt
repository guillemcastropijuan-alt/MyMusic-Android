package com.guillem.mymusic.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.ArtworkUpgrader
import com.guillem.mymusic.data.Quality
import com.guillem.mymusic.data.QualityTier
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que se ha mirado (se queda mientras la app está abierta, para abrir cada grupo) */
object QualityState {
    var audio by mutableStateOf<Map<QualityTier, List<Song>>>(emptyMap())
    var art by mutableStateOf<Map<QualityTier, List<Song>>>(emptyMap())
    var loading by mutableStateOf(true)
    var checked by mutableIntStateOf(0)
    var analyzedVersion = -1
    var upgrading by mutableStateOf<Pair<Int, Int>?>(null)
    var upgradeResult by mutableStateOf<String?>(null)

    suspend fun analyze() {
        val songs = App.library.songs
        loading = true
        checked = 0
        val a = HashMap<QualityTier, MutableList<Song>>()
        val c = HashMap<QualityTier, MutableList<Song>>()
        for (chunk in songs.chunked(40)) {
            val part = withContext(Dispatchers.IO) { chunk.map { Triple(it, Quality.audioTier(it), Quality.artTier(it)) } }
            for ((s, at, ct) in part) {
                a.getOrPut(at) { ArrayList() }.add(s)
                c.getOrPut(ct) { ArrayList() }.add(s)
            }
            checked += chunk.size
        }
        audio = a
        art = c
        loading = false
        analyzedVersion = songs.size
    }

    /** Mejora las carátulas de baja calidad, álbum por álbum */
    suspend fun upgrade(songs: List<Song>) {
        val groups = songs.groupBy { it.album + "|" + (it.albumArtist ?: it.artist) }.values.toList()
        upgrading = 0 to groups.size
        upgradeResult = null
        var improved = 0
        for ((i, g) in groups.withIndex()) {
            improved += runCatching { ArtworkUpgrader.upgrade(g, App.library) }.getOrDefault(0)
            upgrading = (i + 1) to groups.size
        }
        upgrading = null
        upgradeResult = tf("Mejoradas %lld de %lld canciones.", improved, songs.size)
        analyze()
    }
}

/** Ajustes › Calidad: canciones por calidad de sonido (kbps) y carátulas por resolución, de peor a mejor */
@Composable
fun QualityScreen() {
    val library = App.library
    val palette = LocalPalette.current
    val router = LocalRouter.current
    val tab = LocalTab.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(0) }
    val q = QualityState
    LaunchedEffect(Unit) { if (q.analyzedVersion != library.songs.size || q.audio.isEmpty()) q.analyze() }

    ScreenFrame(t("Calidad"), false) { bottom ->
        LazyColumn(Modifier.fillMaxSize().background(palette.grouped), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item {
                Box(Modifier.padding(16.dp)) {
                    Segmented(listOf(0 to t("Sonido"), 1 to t("Carátulas")), mode) { mode = it }
                }
            }
            if (q.loading) item {
                Group {
                    Column(Modifier.padding(16.dp)) {
                        LinearProgressIndicator(progress = { q.checked.toFloat() / maxOf(1, library.songs.size) }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text(tf("Mirando canciones… %lld de %lld", q.checked, library.songs.size), fontSize = 13.sp, color = palette.secondary)
                    }
                }
            } else {
                val sound = mode == 0
                val tiers = if (sound) listOf(QualityTier.low, QualityTier.medium, QualityTier.good, QualityTier.high, QualityTier.lossless)
                else listOf(QualityTier.none, QualityTier.low, QualityTier.medium, QualityTier.good, QualityTier.high)
                val data = if (sound) q.audio else q.art
                item {
                    Group(footer = if (sound) t("Calidad estimada por los kbps del archivo (tamaño ÷ duración). Por debajo de 128 kbps se nota peor; 320 kbps o sin pérdida (FLAC, ALAC, WAV) es lo mejor.")
                    else t("Resolución de la carátula. Por debajo de 300 px se ve borrosa en la pantalla de Sonando; a partir de 600 px se ve bien.")) {
                        // De peor a mejor: lo que hay que revisar sale primero
                        var first = true
                        for (tier in tiers) {
                            val songs = data[tier] ?: emptyList()
                            if (songs.isEmpty()) continue
                            if (!first) RowDivider(38.dp)
                            first = false
                            Row(
                                Modifier.fillMaxWidth().clickable { router.push(tab, Screen.QualitySongs(sound, tier.name)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(tierColor(tier)))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(Quality.label(tier), fontSize = 16.sp, color = palette.primary)
                                    Text(Quality.detail(tier, sound), fontSize = 12.sp, color = palette.secondary)
                                }
                                Text(songs.size.toString(), color = palette.secondary, fontSize = 16.sp)
                                Icon(Icons.Rounded.ChevronRight, null, tint = palette.tertiary)
                            }
                        }
                    }
                }
                if (!sound) {
                    val low = (q.art[QualityTier.low] ?: emptyList()) + (q.art[QualityTier.medium] ?: emptyList())
                    if (low.isNotEmpty() || q.upgradeResult != null) item {
                        Group(footer = t("Busca la misma carátula en grande (en Apple Music y, si no está, en Album of the Year) y solo la cambia si es igual. Si no la encuentra, deja la que hay.")) {
                            val up = q.upgrading
                            if (up != null) Column(Modifier.padding(16.dp)) {
                                LinearProgressIndicator(progress = { up.first.toFloat() / maxOf(1, up.second) }, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                Text(tf("Buscando… %lld de %lld", up.first, up.second), fontSize = 13.sp, color = palette.secondary)
                            } else if (low.isNotEmpty()) SettingRow(t("Mejorar las carátulas de baja calidad"), Icons.Rounded.AutoFixHigh, Color(0xFF34C759), onClick = {
                                // Sigue aunque cambies de pantalla
                                App.scope.launch { q.upgrade(low) }
                            })
                            q.upgradeResult?.let { Text(it, fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(16.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QualitySongsScreen(sound: Boolean, tier: String) {
    val t0 = runCatching { QualityTier.valueOf(tier) }.getOrDefault(QualityTier.low)
    val songs = (if (sound) QualityState.audio else QualityState.art)[t0] ?: emptyList()
    SongListScreen(Quality.label(t0), songs)
}

private fun tierColor(t: QualityTier): Color = when (t) {
    QualityTier.none, QualityTier.low -> Color(0xFFFF3B30)
    QualityTier.medium -> Color(0xFFFF9500)
    QualityTier.good -> Color(0xFFFFCC00)
    QualityTier.high -> Color(0xFF34C759)
    QualityTier.lossless -> Color(0xFF00C7BE)
}
