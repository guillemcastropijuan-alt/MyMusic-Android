package com.guillem.mymusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guillem.mymusic.App
import com.guillem.mymusic.data.AppTab
import com.guillem.mymusic.data.GroupKind
import com.guillem.mymusic.tf
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Pantalla principal: pestañas que se deslizan siguiendo al dedo, mini reproductor y barra de pestañas */
@Composable
fun Root() {

    val router = remember { Router() }
    val settings = App.settings
    val prefs = settings.prefs
    val tabs = prefs.visibleTabs
    val palette = LocalPalette.current
    val library = App.library
    val player = App.player
    val scope = rememberCoroutineScope()

    val pager = rememberPagerState(initialPage = tabs.indexOf(AppTab.albums).coerceAtLeast(0)) { tabs.size }

    // La pestaña activa sigue a la página que se ve
    LaunchedEffect(tabs) {
        snapshotFlow { pager.currentPage }.collect { i -> tabs.getOrNull(i)?.let { router.tab = it } }
    }
    // Si ocultas la pestaña en la que estás, pasa a otra
    LaunchedEffect(tabs) {
        if (router.tab !in tabs) router.pendingTab = tabs.first()
        else if (pager.currentPage != tabs.indexOf(router.tab)) pager.scrollToPage(tabs.indexOf(router.tab))
    }
    LaunchedEffect(router.pendingTab) {
        val target = router.pendingTab ?: return@LaunchedEffect
        val i = tabs.indexOf(target)
        if (i >= 0) {
            router.tab = target
            pager.animateScrollToPage(i)
        }
        router.pendingTab = null
    }

    val density = LocalDensity.current
    var miniHeight by remember { mutableIntStateOf(0) }
    val nowIndex = tabs.indexOf(AppTab.nowPlaying)
    val position = pager.currentPage + pager.currentPageOffsetFraction
    val miniAlpha = if (nowIndex < 0) 1f else abs(position - nowIndex).coerceIn(0f, 1f)

    // La franja de arriba (hora, batería) se funde mientras deslizas hacia Sonando o desde él
    val npTop = if (player.current != null && nowIndex >= 0) nowPlayingTopColor() else palette.background
    val topColor = androidx.compose.ui.graphics.lerp(npTop, palette.background, miniAlpha)
    // Iconos de la barra de estado (hora, batería) siempre visibles sobre el fondo de arriba
    val view = androidx.compose.ui.platform.LocalView.current
    val lightTop = topColor.luminance() > 0.42f
    val lightBottom = !palette.dark
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val c = androidx.core.view.WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = lightTop
            c.isAppearanceLightNavigationBars = lightBottom
        }
    }

    CompositionLocalProvider(LocalRouter provides router) {
        Column(
            Modifier
                .fillMaxSize()
                .background(topColor)
                .statusBarsPadding()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.ime)
        ) {
            if (prefs.tabBarAtTop) TabBar(tabs, router, atTop = true) { tab ->
                val i = tabs.indexOf(tab)
                if (tab == router.tab) router.select(tab) else scope.launch { pager.animateScrollToPage(i) }
            }

            if (library.isScanning && library.scanTotal > 0) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(tf("Leyendo canciones… %lld de %lld", library.scanDone, library.scanTotal), fontSize = 12.sp, color = palette.secondary)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { library.scanDone.toFloat() / maxOf(1, library.scanTotal) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Box(Modifier.weight(1f)) {
                val holder = rememberSaveableStateHolder()
                HorizontalPager(
                    state = pager,
                    userScrollEnabled = prefs.swipeChangesTab,
                    beyondViewportPageCount = 1,
                    key = { tabs[it].name },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val tab = tabs[page]
                    val gap = if (prefs.showMiniPlayer && tab != AppTab.nowPlaying && player.current != null)
                        with(density) { miniHeight.toDp() } else 0.dp
                    CompositionLocalProvider(LocalTab provides tab, LocalMiniGap provides gap) {
                        holder.SaveableStateProvider("tab:${tab.name}") {
                            TabContent(tab, router)
                        }
                    }
                }
                if (prefs.showMiniPlayer && player.current != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { miniHeight = it.height }
                            .alpha(miniAlpha)
                    ) {
                        if (miniAlpha > 0.05f) MiniPlayer { router.goTo(AppTab.nowPlaying) }
                    }
                }
            }

            if (!prefs.tabBarAtTop) TabBar(tabs, router, atTop = false) { tab ->
                val i = tabs.indexOf(tab)
                if (tab == router.tab) router.select(tab) else scope.launch { pager.animateScrollToPage(i) }
            }
        }

        // Si hay copias de canciones que ya están en el móvil, se ofrece borrarlas (una vez por sesión)
        var copiesAsked by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        if (!copiesAsked && library.copies.isNotEmpty() && !library.isScanning) CopiesDialog { copiesAsked = true }

        // Hojas que se abren desde cualquier pantalla
        router.addToPlaylist?.let { ids -> AddToPlaylistSheet(ids) { router.addToPlaylist = null } }
        router.songInfo?.let { song -> SongInfoSheet(song) { router.songInfo = null } }
        router.tagEditor?.let { songs -> TagEditorSheet(songs) { router.tagEditor = null } }
        router.artworkEditor?.let { songs -> ArtworkEditorSheet(songs) { router.artworkEditor = null } }
    }
}

/** Lo que se ve en una pestaña: su pantalla principal o lo que hayas abierto encima */
@Composable
private fun TabContent(tab: AppTab, router: Router) {
    val stack = router.stacks.getValue(tab)
    val top: Screen? = stack.lastOrNull()
    val prefs = App.settings.prefs

    BackHandler(enabled = router.tab == tab && stack.isNotEmpty()) { router.pop(tab) }

    // Deslizar hacia abajo estando arriba del todo: vuelve atrás
    val density = LocalDensity.current
    val pull = remember { mutableStateOf(0f) }
    val connection = remember(tab) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0) pull.value += available.y
                else if (consumed.y < 0) pull.value = 0f
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val threshold = with(density) { 150.dp.toPx() }
                if (pull.value > threshold && App.settings.prefs.swipeDownGoesBack) router.pop(tab)
                pull.value = 0f
                return Velocity.Zero
            }
        }
    }

    val holder = rememberSaveableStateHolder()
    val depth = stack.size
    var lastDepth by remember { mutableIntStateOf(depth) }
    val forward = depth >= lastDepth
    LaunchedEffect(depth) { lastDepth = depth }

    Box(Modifier.fillMaxSize().then(if (top != null && prefs.swipeDownGoesBack) Modifier.nestedScroll(connection) else Modifier)) {
        AnimatedContent(
            targetState = top,
            contentKey = { it?.key ?: "root" },
            transitionSpec = {
                if (forward) (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith fadeOut(tween(150))
                else fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(200)))
            },
            label = "stack",
        ) { screen ->
            holder.SaveableStateProvider(screen?.key ?: "root:${router.resetToken}") {
                if (screen == null) RootScreen(tab) else ScreenContent(screen)
            }
        }
    }
}

@Composable
private fun RootScreen(tab: AppTab) {
    when (tab) {
        AppTab.queue -> QueueScreen()
        AppTab.nowPlaying -> NowPlayingScreen()
        AppTab.albums -> AlbumsScreen(isRoot = true)
        AppTab.artists -> ArtistsScreen(isRoot = true)
        AppTab.genres -> GroupListScreen(GroupKind.GENRE, isRoot = true)
        AppTab.lists -> LibraryScreen()
        AppTab.search -> SearchScreen()
        AppTab.settings -> SettingsScreen()
    }
}

@Composable
private fun ScreenContent(screen: Screen) {
    when (screen) {
        is Screen.AlbumDetail -> AlbumDetailScreen(screen.id)
        is Screen.ArtistDetail -> ArtistDetailScreen(screen.id, screen.albumArtists)
        is Screen.GroupList -> GroupListScreen(screen.kind, isRoot = false)
        is Screen.GroupSongs -> GroupSongsScreen(screen.kind, screen.id)
        is Screen.SongList -> SongListKindScreen(screen.kind)
        is Screen.PlaylistDetail -> PlaylistScreen(screen.id)
        Screen.Albums -> AlbumsScreen(isRoot = false)
        Screen.Artists -> ArtistsScreen(isRoot = false)
        Screen.AllSongs -> AllSongsScreen()
        Screen.Customize -> CustomizeScreen()
        Screen.PlaybackSettings -> PlaybackSettingsScreen()
        Screen.LibrarySettings -> LibrarySettingsScreen()
        Screen.ArtistExceptions -> ArtistExceptionsScreen()
        Screen.Excluded -> ExcludedScreen()
        Screen.CompleteData -> CompleteDataScreen()
        Screen.Stats -> StatsScreen()
        Screen.Folders -> FoldersScreen()
        Screen.Equalizer -> EqualizerScreen()
        Screen.SampleRates -> SampleRateScreen()
        is Screen.SampleRateSongs -> SampleRateSongsScreen(screen.rate)
        is Screen.SmartListDetail -> SmartListScreen(screen.id)
        Screen.Quality -> QualityScreen()
        is Screen.QualitySongs -> QualitySongsScreen(screen.sound, screen.tier)
    }
}

/** Barra de pestañas (abajo o arriba), según el diseño. Tocar la pestaña en la que ya estás vuelve a su pantalla principal. */
@Composable
private fun TabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    when (LocalSkin.current.tabBar) {
        com.guillem.mymusic.data.Skin.TabBarStyle.spotify -> SpotifyTabBar(tabs, router, atTop, onSelect)
        com.guillem.mymusic.data.Skin.TabBarStyle.floating -> FloatingTabBar(tabs, router, atTop, onSelect)
        com.guillem.mymusic.data.Skin.TabBarStyle.textUnderline -> TextTabBar(tabs, router, atTop, onSelect)
        com.guillem.mymusic.data.Skin.TabBarStyle.dots -> DotsTabBar(tabs, router, atTop, onSelect)
        else -> ClassicTabBar(tabs, router, atTop, onSelect)
    }
}

/** Fondo de la barra: siempre del color de fondo elegido (sin que se transparente nada) */
@Composable
private fun TabBarFrame(atTop: Boolean, divider: Boolean = true, background: androidx.compose.ui.graphics.Brush? = null, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (background != null) Modifier.background(background) else Modifier.background(palette.background))
            .then(if (atTop) Modifier else Modifier.navigationBarsPadding())
    ) {
        if (!atTop && divider) HorizontalDivider(color = palette.separator, thickness = 0.5.dp)
        content()
        if (atTop && divider) HorizontalDivider(color = palette.separator, thickness = 0.5.dp)
    }
}

@Composable
private fun ClassicTabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    val palette = LocalPalette.current
    val brand = accent
    val labels = App.settings.prefs.showTabLabels
    TabBarFrame(atTop) {
        Row(Modifier.fillMaxWidth()) {
            for (tab in tabs) {
                val selected = router.tab == tab
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) }
                        .padding(top = 7.dp, bottom = if (labels) 5.dp else 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BouncyTabIcon(tab, selected, if (selected) brand else palette.secondary, if (labels) 25.dp else 28.dp)
                    if (labels) Text(
                        tab.title, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                        color = if (selected) brand else palette.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Diseño 1: iconos en blanco, la elegida más grande y en negrita, fundido hacia el fondo */
@Composable
private fun SpotifyTabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    val palette = LocalPalette.current
    val labels = App.settings.prefs.showTabLabels
    val fade = androidx.compose.ui.graphics.Brush.verticalGradient(
        if (atTop) listOf(palette.background, palette.background.copy(alpha = 0.85f)) else listOf(palette.background.copy(alpha = 0.85f), palette.background)
    )
    TabBarFrame(atTop, divider = false, background = fade) {
        Row(Modifier.fillMaxWidth()) {
            for (tab in tabs) {
                val selected = router.tab == tab
                val scale by androidx.compose.animation.core.animateFloatAsState(if (selected) 1.08f else 1f, label = "s")
                Column(
                    Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) }
                        .padding(top = 10.dp, bottom = if (atTop) 8.dp else 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(tabIcon(tab), tab.title, tint = if (selected) palette.primary else palette.secondary, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                    if (labels) Text(
                        tab.title, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) palette.primary else palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Diseño 2: cápsula flotante con la pestaña elegida resaltada */
@Composable
private fun FloatingTabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    val palette = LocalPalette.current
    val brand = accent
    val labels = App.settings.prefs.showTabLabels
    TabBarFrame(atTop, divider = false) {
        Row(
            Modifier
                .padding(start = 14.dp, end = 14.dp, top = if (atTop) 4.dp else 6.dp, bottom = 6.dp)
                .fillMaxWidth()
                .shadow(14.dp, androidx.compose.foundation.shape.CircleShape)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(palette.card)
                .padding(5.dp)
        ) {
            for (tab in tabs) {
                val selected = router.tab == tab
                val bg by androidx.compose.animation.animateColorAsState(if (selected) palette.primary.copy(alpha = 0.1f) else androidx.compose.ui.graphics.Color.Transparent, label = "bg")
                Column(
                    Modifier.weight(1f).clip(androidx.compose.foundation.shape.CircleShape).background(bg)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BouncyTabIcon(tab, selected, if (selected) brand else palette.primary.copy(alpha = 0.75f), 22.dp)
                    if (labels) Text(
                        tab.title, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                        color = if (selected) brand else palette.primary.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Diseño 3: solo texto, con una raya debajo de la elegida */
@Composable
private fun TextTabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    val palette = LocalPalette.current
    val brand = accent
    val scroll = androidx.compose.foundation.rememberScrollState()
    TabBarFrame(atTop) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = 18.dp, end = 18.dp, top = if (atTop) 6.dp else 10.dp, bottom = if (atTop) 0.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            for (tab in tabs) {
                val selected = router.tab == tab
                Column(
                    Modifier.width(IntrinsicSize.Max).clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        tab.title.uppercase(), fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) brand else palette.secondary, maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (selected) brand else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
    }
}

/** Diseño 4: iconos redondeados, una burbuja y un punto debajo de la elegida */
@Composable
private fun DotsTabBar(tabs: List<AppTab>, router: Router, atTop: Boolean, onSelect: (AppTab) -> Unit) {
    val palette = LocalPalette.current
    val brand = accent
    TabBarFrame(atTop) {
        Row(Modifier.fillMaxWidth()) {
            for (tab in tabs) {
                val selected = router.tab == tab
                val bubble by androidx.compose.animation.animateColorAsState(if (selected) brand.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent, label = "b")
                Column(
                    Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) }
                        .padding(top = 6.dp, bottom = if (atTop) 4.dp else 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(44.dp, 34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(bubble), contentAlignment = Alignment.Center) {
                        BouncyTabIcon(tab, selected, if (selected) brand else palette.secondary, 23.dp)
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.size(5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (selected) brand else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
    }
}

/** Icono de pestaña que rebota al seleccionarla (se encoge y salta, como en iPhone) */
@Composable
private fun BouncyTabIcon(tab: AppTab, selected: Boolean, tint: androidx.compose.ui.graphics.Color, size: androidx.compose.ui.unit.Dp) {
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    val lift = remember { androidx.compose.animation.core.Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) { first = false; return@LaunchedEffect }
        if (!selected) return@LaunchedEffect
        launch {
            lift.animateTo(-5f, androidx.compose.animation.core.tween(110))
            lift.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f))
        }
        scale.animateTo(0.78f, androidx.compose.animation.core.tween(90))
        scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 600f))
    }
    val animatedTint by androidx.compose.animation.animateColorAsState(tint, androidx.compose.animation.core.tween(180), label = "tint")
    Icon(
        tabIcon(tab), contentDescription = tab.title, tint = animatedTint,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationY = lift.value * density
            }
    )
}
