package com.guillem.mymusic.ui

import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.guillem.mymusic.data.ArtistPhotoStore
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.ArtistEntry
import com.guillem.mymusic.data.SearchPlace
import com.guillem.mymusic.data.Text as TextUtil
import com.guillem.mymusic.t
import com.guillem.mymusic.tf

fun artistSubtitle(a: ArtistEntry): String {
    val albums = if (a.albums.size == 1) t("1 álbum") else tf("%lld álbumes", a.albums.size)
    val songs = if (a.songs.size == 1) t("1 canción") else tf("%lld canciones", a.songs.size)
    return "$albums · $songs"
}

/** Artistas: "Artistas de álbum" y "Artistas" (las colaboraciones salen en cada artista por separado) */
@Composable
fun ArtistsScreen(isRoot: Boolean) {
    val library = App.library
    val settings = App.settings
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    var chosen by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val albumFirst = settings.artistsAlbumFirst
    val albumArtists = chosen ?: albumFirst
    val artists = library.artists(albumArtists).filter { query.isEmpty() || TextUtil.contains(it.name, query) }

    ScreenFrame(
        if (albumArtists) t("Artistas de álbum") else t("Artistas"), isRoot, SearchPlace.artists, query, { query = it },
        if (albumArtists) t("Buscar artista de álbum") else t("Buscar artista")
    ) { bottom ->
        if (library.songs.isEmpty()) { NoMusicState(); return@ScreenFrame }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            item(key = "picker") {
                val options = if (albumFirst) listOf(true to t("Artistas de álbum"), false to t("Artistas"))
                else listOf(false to t("Artistas"), true to t("Artistas de álbum"))
                Segmented(options, albumArtists, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { chosen = it }
            }
            items(artists, key = { it.id }) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { router.push(tab, Screen.ArtistDetail(a.id, albumArtists)) }.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtistPhoto(a.name, a.coverSong, 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.primary)
                        Text(artistSubtitle(a), fontSize = 14.sp, color = palette.secondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistDetailScreen(artistID: String, albumArtists: Boolean) {
    val library = App.library
    val player = App.player
    val router = LocalRouter.current
    val tab = LocalTab.current
    val palette = LocalPalette.current
    val artist = library.artists(albumArtists).firstOrNull { it.id == artistID }
        ?: library.artists(!albumArtists).firstOrNull { it.id == artistID }
    if (artist == null) {
        ScreenFrame(t("Artista"), false) { EmptyState(t("Artista no encontrado"), icon = Icons.Rounded.Person) }
        return
    }
    val context = LocalContext.current
    var photoTarget by remember { mutableStateOf("") }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { ArtistPhotoStore.setCustom(it, photoTarget) }
    }
    val singles = artist.songs.filter { library.isSingle(it) }
    val columns = 3

    ScreenFrame(artist.name, false) { bottom ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            item(key = "header") {
                val skin = LocalSkin.current
                var photoMenu by remember { mutableStateOf(false) }
                // La foto (mantén pulsado para cambiarla)
                @Composable
                fun photo(size: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape = CircleShape, modifier: Modifier = Modifier) {
                    Box(modifier) {
                        Box(Modifier.combinedClickable(onClick = {}, onLongClick = { photoMenu = true })) {
                            ArtistPhoto(artist.name, artist.coverSong, size, shape)
                        }
                        DropdownMenu(photoMenu, { photoMenu = false }) {
                            MenuItem(t("Elegir foto"), Icons.Rounded.Photo) {
                                photoMenu = false
                                photoTarget = artist.name
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            MenuItem(t("Buscar en internet"), Icons.Rounded.Refresh) { photoMenu = false; ArtistPhotoStore.searchAgain(artist.name) }
                            MenuItem(t("Quitar foto"), Icons.Rounded.Delete, destructive = true) { photoMenu = false; ArtistPhotoStore.remove(artist.name) }
                        }
                    }
                }
                when (skin) {
                    com.guillem.mymusic.data.Skin.spotify, com.guillem.mymusic.data.Skin.appleMusic -> {
                        // Foto grande de lado a lado con el nombre encima
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val w = maxWidth
                            Column {
                                Box(Modifier.fillMaxWidth().height(w * (if (skin == com.guillem.mymusic.data.Skin.spotify) 0.85f else 0.95f)).clip(androidx.compose.ui.graphics.RectangleShape)) {
                                    photo(w, androidx.compose.ui.graphics.RectangleShape)
                                    Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f))))
                                    Text(artist.name, fontSize = 44.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, lineHeight = 46.sp,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
                                }
                                Text(artistSubtitle(artist), fontSize = 13.sp, color = palette.secondary, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
                                PlayShuffleButtons(artist.songs, artist.name, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp))
                            }
                        }
                    }
                    com.guillem.mymusic.data.Skin.musicolet -> Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            photo(90.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, color = palette.primary)
                                Text(artistSubtitle(artist), fontSize = 12.sp, color = palette.secondary)
                            }
                        }
                        PlayShuffleButtons(artist.songs, artist.name, Modifier.padding(top = 12.dp))
                    }
                    com.guillem.mymusic.data.Skin.vinyl -> ColorHeader(artist.coverSong) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = 20.dp).size(220.dp).shadow(18.dp, CircleShape).clip(CircleShape).background(Color(0xFF141414)), contentAlignment = Alignment.Center) {
                                for (i in 0 until 3) Box(Modifier.size(220.dp - (i * 18).dp).border(0.7.dp, Color.White.copy(alpha = 0.08f), CircleShape))
                                photo(150.dp)
                            }
                            Text(artist.name, fontSize = 32.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, color = palette.primary, modifier = Modifier.padding(top = 10.dp))
                            Text(artistSubtitle(artist), fontSize = 13.sp, color = palette.secondary)
                            PlayShuffleButtons(artist.songs, artist.name, Modifier.padding(top = 12.dp, bottom = 12.dp))
                        }
                    }
                    else -> ColorHeader(artist.coverSong) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            photo(170.dp, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp).shadow(20.dp, CircleShape))
                            Text(artist.name, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, color = palette.primary)
                            Text(artistSubtitle(artist), fontSize = 13.sp, color = palette.secondary)
                            PlayShuffleButtons(artist.songs, artist.name, Modifier.padding(top = 14.dp, bottom = 12.dp))
                        }
                    }
                }
            }
            if (artist.albums.isNotEmpty()) {
                item(key = "albumsHeader") { ListHeader(t("Álbumes")) }
                val rows = artist.albums.chunked(columns)
                items(rows.size, key = { "albums$it" }) { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (album in rows[r]) AlbumCell(album, Modifier.weight(1f)) { router.push(tab, Screen.AlbumDetail(album.id)) }
                        repeat(columns - rows[r].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            // Singles del artista, entre los álbumes y todas las canciones
            if (singles.isNotEmpty()) {
                item(key = "singlesHeader") { ListHeader(library.singlesName) }
                items(singles.size, key = { "s" + singles[it].id }) { i ->
                    SongRow(singles[i], { player.play(singles, i, artist.name + " · " + library.singlesName) })
                }
            }
            item(key = "songsHeader") { ListHeader(t("Canciones")) }
            items(artist.songs.size, key = { "a" + artist.songs[it].id }) { i ->
                SongRow(artist.songs[i], { player.play(artist.songs, i, artist.name) })
            }
        }
    }
}
