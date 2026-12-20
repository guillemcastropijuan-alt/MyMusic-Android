package com.guillem.mymusic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Album
import com.guillem.mymusic.data.Text as TextUtil
import com.guillem.mymusic.t
import com.guillem.mymusic.tf

/** Buscar: canciones, álbumes y artistas a la vez, con sugerencias y búsquedas recientes */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen() {
    val library = App.library
    val player = App.player
    val settings = App.settings
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var query by remember { mutableStateOf(settings.getString("searchQuery", "")) }
    var recentRaw by remember { mutableStateOf(settings.getString("recentSearches", "")) }
    var suggestions by remember { mutableStateOf<List<Album>>(emptyList()) }
    LaunchedEffect(library.songs.size) { if (suggestions.isEmpty()) suggestions = library.albums.shuffled().take(10) }

    val recent = recentRaw.split('\n').filter { it.isNotEmpty() }
    fun rememberSearch(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        val list = listOf(q) + recent.filter { !it.equals(q, ignoreCase = true) }
        recentRaw = list.take(20).joinToString("\n")
        settings.putString("recentSearches", recentRaw)
    }
    fun forget(text: String) {
        recentRaw = recent.filter { it != text }.joinToString("\n")
        settings.putString("recentSearches", recentRaw)
    }
    fun setQuery(q: String) { query = q; settings.putString("searchQuery", q) }

    val q = query.trim()
    val songs = if (q.isEmpty()) emptyList() else library.search(q).take(100)
    val albums = if (q.isEmpty()) emptyList() else library.albums.filter { TextUtil.contains(it.name, q) || TextUtil.contains(it.artist, q) }.take(30)
    val artists = if (q.isEmpty()) emptyList() else library.artists(false).filter { TextUtil.contains(it.name, q) }.take(20)

    Column(Modifier.fillMaxSize()) {
        TitleBar(t("Buscar"), true)
        SearchField(query, ::setQuery, t("Canciones, álbumes o artistas"))
        Box(Modifier.weight(1f)) {
            if (q.isEmpty() && library.songs.isEmpty()) { EmptyState(t("Busca en tu música"), icon = Icons.Rounded.Search); return@Box }
            if (q.isNotEmpty() && songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) { EmptyState(tf("No hay resultados para «%@»", q), icon = Icons.Rounded.Search); return@Box }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniGap.current + 8.dp)) {
                if (q.isEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t("Para descubrir"), fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { suggestions = library.albums.shuffled().take(10) }) { Icon(Icons.Rounded.Refresh, null, tint = accent) }
                        }
                        SettingRow(t("Todo en aleatorio"), Icons.Rounded.Shuffle, accent, onClick = {
                            player.playInNewQueue(library.songs, t("Aleatorio"), shuffle = true)
                        })
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(suggestions, key = { it.id }) { a ->
                                AlbumCell(a, Modifier.width(120.dp)) { router.push(tab, Screen.AlbumDetail(a.id)) }
                            }
                        }
                    }
                    val skin = LocalSkin.current
                    if (skin != com.guillem.mymusic.data.Skin.original && skin != com.guillem.mymusic.data.Skin.musicolet) item(key = "browse") {
                        Text(t("Explorar todo"), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.primary, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 10.dp))
                        BrowseGenresGrid { id -> router.push(tab, Screen.GroupSongs(com.guillem.mymusic.data.GroupKind.GENRE, id)) }
                    }
                    if (recent.isNotEmpty()) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t("Búsquedas recientes"), fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { recentRaw = ""; settings.putString("recentSearches", "") }) { Text(t("Borrar"), color = accent) }
                            }
                        }
                        items(recent, key = { "r$it" }) { item ->
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                Row(
                                    Modifier.fillMaxWidth().combinedClickable(onClick = { setQuery(item) }, onLongClick = { menu = true }).padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.History, null, tint = palette.secondary)
                                    Spacer(Modifier.width(12.dp))
                                    Text(item, modifier = Modifier.weight(1f), fontSize = 16.sp)
                                    Icon(Icons.AutoMirrored.Rounded.CallMade, null, tint = palette.tertiary, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(menu, { menu = false }) {
                                    MenuItem(t("Quitar del historial"), Icons.Rounded.Delete, destructive = true) { menu = false; forget(item) }
                                }
                            }
                        }
                    }
                }
                if (artists.isNotEmpty()) {
                    item { ListHeader(t("Artistas")) }
                    items(artists, key = { "a" + it.id }) { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable { rememberSearch(q); router.push(tab, Screen.ArtistDetail(a.id, false)) }.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtistPhoto(a.name, a.coverSong, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(a.name, fontSize = 16.sp, maxLines = 1)
                        }
                    }
                }
                if (albums.isNotEmpty()) {
                    item { ListHeader(t("Álbumes")) }
                    items(albums, key = { "b" + it.id }) { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable { rememberSearch(q); router.push(tab, Screen.AlbumDetail(a.id)) }.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(a.coverSong, Modifier.size(40.dp), 6.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(a.name, fontSize = 16.sp, maxLines = 1)
                                Text(a.artist, fontSize = 12.sp, color = palette.secondary, maxLines = 1)
                            }
                        }
                    }
                }
                if (songs.isNotEmpty()) {
                    item { ListHeader(t("Canciones")) }
                    items(songs.size, key = { "c" + songs[it].id }) { i ->
                        SongRow(songs[i], { rememberSearch(q); player.play(songs, i, tf("Búsqueda: %@", q)) })
                    }
                }
            }
        }
    }
}
