package net.reiga7953.otonaru.ui

import net.reiga7953.otonaru.shared.folder
import net.reiga7953.otonaru.shared.Track
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Playlist
import net.reiga7953.otonaru.shared.ThemeMode
import net.reiga7953.otonaru.shared.Work

@Composable
fun OtonaruApp(library: Library, player: AudioPlayer, sleepTimer: SleepTimer) {
    val settings by library.settings.collectAsState()
    OtonaruTheme(dark = settings.theme.isDark()) {
        CompositionLocalProvider(LocalStrings provides stringsFor(settings.language)) { AppContent(library, player, sleepTimer) }
    }
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** タブの上に積む画面。戻ると 1 つ前に戻る（タグから検索 → 戻ると作品詳細、など）。 */
private sealed interface Route {
    class WorkRoute(val work: Work) : Route
    class PlaylistRoute(playlist: Playlist, val model: BrowseModel) : Route {
        /** 名前を変えたら差し替える。 */
        var playlist by mutableStateOf(playlist)
    }
    class SearchRoute(val title: String, val model: BrowseModel) : Route
    class NamesRoute(val model: NamesModel) : Route
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppContent(library: Library, player: AudioPlayer, sleepTimer: SleepTimer) {
    val scope = rememberCoroutineScope()
    val settings by library.settings.collectAsState()
    val browse = remember { BrowseModel(scope, settings.globalFilter) { page, order, keyword -> library.works(page, order, keyword) } }
    val search = remember {
        BrowseModel(scope, settings.globalFilter, autoLoad = false) { page, order, keyword -> library.works(page, order, keyword) }
    }
    // ダウンロードタブで初めて開いたときに読み込む。サーバーを変えたら作り直す
    val local = remember(settings.localServer) { BrowseModel(scope, autoLoad = false) { page, _, _ -> library.localWorks(page) } }
    var showLocal by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // プレイリストを開いて戻っても、同じページを見せる
    var playlistsPage by rememberSaveable(settings.userName) { mutableIntStateOf(1) }
    val stack = remember { mutableStateListOf<Route>() }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val state by player.state.collectAsState()
    val s = LocalStrings.current

    LaunchedEffect(settings.globalFilter) {
        browse.onFilterChanged(settings.globalFilter)
        search.onFilterChanged(settings.globalFilter)
    }
    PlatformBackHandler(enabled = stack.isNotEmpty()) { stack.removeLast() }

    // API の失敗は M3 のスナックバーで知らせる（Android・デスクトップでトーストに当たるもの）
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s) {
        library.failures.collect { failure ->
            snackbar.showSnackbar(
                when {
                    failure.sessionExpired -> s.sessionExpired
                    failure.otherLocalServer -> s.otherLocalServer
                    failure.noLocalServer -> s.noLocalServer
                    failure.status != null -> "${s.requestFailed} (HTTP ${failure.status})"
                    else -> s.requestFailed
                }
            )
        }
    }
    // 起動時にログインがまだ有効か確かめる（期限切れならログアウトし、上のスナックバーで知らせる）
    LaunchedEffect(library) { library.checkSession() }

    // カードのメニューを開く前に確かめておく（開いてから項目が増えないように）
    LaunchedEffect(settings.localServer) { library.checkDownloadServer() }

    // Work.key だけ分かっている作品は、作品情報が届いてから開く。届くまでの連打で同じ作品を積まない（失敗はスナックバー）
    var opening by remember { mutableStateOf<Job?>(null) }
    fun selectTab(index: Int) {
        tab = index
        stack.clear()
        // 開こうとしていた作品は前のタブのもの。届いても新しいタブに積まない
        opening?.cancel()
    }
    fun openWork(work: Work) = stack.add(Route.WorkRoute(work))
    var openingByKey by remember { mutableStateOf<Job?>(null) }
    fun openWorkByKey(key: String) {
        if (openingByKey?.isActive == true) return
        // ランダム再生が選んでいる途中なら、後から押したこちらだけを開く
        opening?.cancel()
        openingByKey = scope.launch {
            try {
                openWork(library.work(key))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        opening = openingByKey
    }
    fun openPlaylist(playlist: Playlist) = stack.add(
        Route.PlaylistRoute(playlist, BrowseModel(scope) { page, _, keyword -> library.playlistWorks(playlist, page, keyword) })
    )
    fun openSearch(title: String, keyword: String) = stack.add(
        Route.SearchRoute(title, BrowseModel(scope, settings.globalFilter) { page, order, _ -> library.works(page, order, keyword) })
    )

    // カードの操作。作品ページを開かずに使うので、トラック一覧はここで取る（失敗はスナックバー）
    suspend fun tracksOf(work: Work): List<Track> = try {
        library.tracks(work)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
    // 作品ページの再生と同じく、フォルダーしか無ければ作品全体
    fun playTracks(work: Work, tracks: List<Track>) {
        if (tracks.isNotEmpty()) player.play(library.queue(work, tracks.folder("").tracks.ifEmpty { tracks }), 0)
    }
    // 一覧が届く前に別の再生（作品ページの曲も）を押したら、後から押したほうだけを流す
    var starting by remember { mutableStateOf<Job?>(null) }
    val actions = remember(library, player, s) {
        fun notify(message: String) {
            scope.launch { snackbar.showSnackbar(message) }
        }
        WorkActions(
            library,
            open = { openWork(it) },
            play = { work ->
                starting?.cancel()
                starting = scope.launch { playTracks(work, tracksOf(work)) }
            },
            download = { work ->
                scope.launch {
                    val tracks = tracksOf(work)
                    if (tracks.isEmpty()) return@launch
                    val done = tracks.all { library.localPath(work, it) != null }
                    if (!done) library.download(work, tracks)
                    notify(if (done) s.downloaded else s.downloadStarted)
                }
            },
            downloadToServer = { work ->
                scope.launch {
                    try {
                        notify(if (library.downloadToLocalServer(work)) s.serverDownloadStarted else s.serverDownloadUnsupported)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // スナックバーで知らせ済み（Library.failures）
                    }
                }
            },
            notify = ::notify,
        )
    }

    // サイトの Random Play は作品ページを開くだけだが、名前のとおり流し始める
    var pickingRandom by remember { mutableStateOf(false) }
    fun playRandom() {
        opening?.cancel()
        starting?.cancel()
        pickingRandom = true
        val job = scope.launch {
            try {
                val work = library.randomWork()
                if (work == null) {
                    actions.notify(s.noWorks)
                } else {
                    // 先に取っておくと、作品ページは同じ応答を HTTP キャッシュから読む。取れなければページだけ開き、そこで読み直せる
                    val tracks = tracksOf(work)
                    openWork(work)
                    playTracks(work, tracks)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // スナックバーで知らせ済み（Library.failures）
            }
        }
        // 待っている間に別のタブへ移るか、別の再生を始めたら取り消す
        opening = job
        starting = job
        job.invokeOnCompletion { pickingRandom = false }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val top = stack.lastOrNull()
            if (top != null) {
                val title = when (top) {
                    is Route.WorkRoute -> top.work.sourceId.ifEmpty { top.work.title }
                    is Route.PlaylistRoute -> s.name(top.playlist)
                    is Route.SearchRoute -> top.title
                    is Route.NamesRoute -> s.label(top.model.kind)
                }
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = { stack.removeLast() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                        }
                    },
                    actions = {
                        if (top is Route.PlaylistRoute && top.playlist.isEditableBy(settings.userName)) {
                            PlaylistActions(library, top.playlist, onRenamed = { top.playlist = it }, onDeleted = { stack.remove(top) })
                        }
                    },
                )
            } else {
                TopAppBar(title = { Text(listOf("otonaru", s.search, s.playlists, s.history, s.downloads, s.settings)[tab]) })
            }
        },
        bottomBar = {
            Column {
                if (state.item != null) MiniPlayer(state, player, onOpen = { showPlayer = true })
                NavigationBar {
                    listOf(
                        Icons.Filled.Home to s.home,
                        Icons.Filled.Search to s.search,
                        Icons.AutoMirrored.Filled.QueueMusic to s.playlists,
                        Icons.Filled.History to s.history,
                        Icons.Filled.Download to s.downloads,
                        Icons.Filled.Settings to s.settings,
                    ).forEachIndexed { index, (icon, label) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { selectTab(index) },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (val top = stack.lastOrNull()) {
            is Route.WorkRoute -> WorkScreen(
                top.work, library, state, modifier,
                onPlay = { queue, index -> starting?.cancel(); player.play(queue, index) },
                onDownloadToServer = { actions.downloadToServer(top.work) },
                onSearch = ::openSearch,
                onOpenWork = ::openWorkByKey,
            )
            is Route.PlaylistRoute -> PlaylistScreen(top.model, actions, modifier)
            is Route.SearchRoute -> SearchResultsScreen(top.model, actions, modifier)
            is Route.NamesRoute -> NamesScreen(library, top.model, onOpen = { openSearch(it.title, it.text) }, modifier)
            null -> when (tab) {
                0 -> BrowseScreen(browse, actions, modifier)
                1 -> SearchScreen(
                    search,
                    actions,
                    onNames = { stack.add(Route.NamesRoute(NamesModel(it))) },
                    onRandom = ::playRandom,
                    pickingRandom,
                    modifier,
                )
                2 -> PlaylistsScreen(library, playlistsPage, onPage = { playlistsPage = it }, onOpen = ::openPlaylist, modifier)
                3 -> HistoryScreen(actions, modifier)
                4 -> DownloadsScreen(actions, local, showLocal, onShowLocal = { showLocal = it }, modifier)
                else -> SettingsScreen(library, modifier)
            }
        }
    }

    if (showPlayer && state.item != null) {
        val workKey = state.item?.workKey
        PlayerSheet(
            state, player, sleepTimer, settings.rewindSeconds, settings.forwardSeconds,
            onDismiss = { showPlayer = false },
            onOpenWork = workKey?.let { key ->
                {
                    showPlayer = false
                    // 開いているのがその作品なら、閉じるだけ
                    if ((stack.lastOrNull() as? Route.WorkRoute)?.work?.key != key) openWorkByKey(key)
                }
            },
        )
    }
}
