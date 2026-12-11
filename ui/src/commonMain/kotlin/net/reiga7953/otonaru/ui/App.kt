package net.reiga7953.otonaru.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Playlist
import net.reiga7953.otonaru.shared.ThemeMode
import net.reiga7953.otonaru.shared.Work

@Composable
fun OtonaruApp(library: Library, player: AudioPlayer) {
    val settings by library.settings.collectAsState()
    OtonaruTheme(dark = settings.theme.isDark()) {
        CompositionLocalProvider(LocalStrings provides stringsFor(settings.language)) { AppContent(library, player) }
    }
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppContent(library: Library, player: AudioPlayer) {
    val scope = rememberCoroutineScope()
    val browse = remember { BrowseModel(scope, library.settings.value.globalFilter) { page, order, keyword -> library.works(page, order, keyword) } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf<Work?>(null) }
    var openedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val playlistModel = remember(openedPlaylist?.id) {
        openedPlaylist?.let { playlist -> BrowseModel(scope) { page, _, _ -> library.playlistWorks(playlist, page) } }
    }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val state by player.state.collectAsState()
    val settings by library.settings.collectAsState()
    val s = LocalStrings.current

    LaunchedEffect(settings.globalFilter) { browse.onFilterChanged(settings.globalFilter) }
    // 戻るは「作品詳細 → プレイリストの中身 → タブ」の順に閉じる
    PlatformBackHandler(enabled = opened != null || openedPlaylist != null) {
        if (opened != null) opened = null else openedPlaylist = null
    }
    fun selectTab(index: Int) {
        tab = index
        opened = null
        openedPlaylist = null
    }

    Scaffold(
        topBar = {
            val work = opened
            val playlist = openedPlaylist
            if (work != null || playlist != null) {
                TopAppBar(
                    title = {
                        Text(work?.sourceId ?: s.name(playlist!!), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (work != null) opened = null else openedPlaylist = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                        }
                    },
                )
            } else {
                TopAppBar(title = { Text(listOf("otonaru", s.playlists, s.downloads, s.settings)[tab]) })
            }
        },
        bottomBar = {
            Column {
                if (state.item != null) MiniPlayer(state, player, onOpen = { showPlayer = true })
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { selectTab(0) },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text(s.home) },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { selectTab(1) },
                        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                        label = { Text(s.playlists) },
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { selectTab(2) },
                        icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                        label = { Text(s.downloads) },
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { selectTab(3) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text(s.settings) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val work = opened
        val playlist = playlistModel
        when {
            work != null -> WorkScreen(
                work, library, player, state, modifier,
                onTag = { tag -> browse.keyword = tag; browse.search(); selectTab(0) },
            )
            playlist != null -> PlaylistScreen(playlist, onOpen = { opened = it }, modifier)
            tab == 0 -> BrowseScreen(browse, onOpen = { opened = it }, modifier)
            tab == 1 -> PlaylistsScreen(library, onOpen = { openedPlaylist = it }, modifier)
            tab == 2 -> DownloadsScreen(library, onOpen = { opened = it }, modifier)
            else -> SettingsScreen(library, modifier)
        }
    }

    if (showPlayer && state.item != null) PlayerSheet(state, player, settings.rewindSeconds, settings.forwardSeconds, onDismiss = { showPlayer = false })
}
