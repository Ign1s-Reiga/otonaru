package net.reiga7953.otonaru.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    val browse = remember { BrowseModel(library, scope) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf<Work?>(null) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val state by player.state.collectAsState()
    val settings by library.settings.collectAsState()
    val s = LocalStrings.current

    LaunchedEffect(settings.globalFilter) { browse.onFilterChanged(settings.globalFilter) }
    PlatformBackHandler(enabled = opened != null) { opened = null }

    Scaffold(
        topBar = {
            val work = opened
            if (work != null) {
                TopAppBar(
                    title = { Text(work.sourceId, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = { opened = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                        }
                    },
                )
            } else {
                TopAppBar(title = { Text(listOf("otonaru", s.downloads, s.settings)[tab]) })
            }
        },
        bottomBar = {
            Column {
                if (state.item != null) MiniPlayer(state, player, onOpen = { showPlayer = true })
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0; opened = null },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text(s.home) },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1; opened = null },
                        icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                        label = { Text(s.downloads) },
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2; opened = null },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text(s.settings) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val work = opened
        when {
            work != null -> WorkScreen(
                work, library, player, state, modifier,
                onTag = { tag -> browse.keyword = tag; browse.search(); opened = null; tab = 0 },
            )
            tab == 0 -> BrowseScreen(browse, onOpen = { opened = it }, modifier)
            tab == 1 -> DownloadsScreen(library, onOpen = { opened = it }, modifier)
            else -> SettingsScreen(library, modifier)
        }
    }

    if (showPlayer && state.item != null) PlayerSheet(state, player, settings.rewindSeconds, settings.forwardSeconds, onDismiss = { showPlayer = false })
}
