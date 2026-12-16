package net.reiga7953.otonaru.ui

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.clickable
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import net.reiga7953.otonaru.shared.Pagination
import kotlinx.coroutines.CoroutineScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Playlist
import net.reiga7953.otonaru.shared.Work

/** asmr.one アカウントのプレイリスト一覧。未ログインならログインを促す。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(library: Library, onOpen: (Playlist) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val settings by library.settings.collectAsState()
    if (settings.userName == null) {
        Message(s.loginRequired, s.loginRequiredHint, modifier)
        return
    }

    val scope = rememberCoroutineScope()
    val model = remember(settings.userName) { PlaylistsModel(library, scope).also { it.load(1) } }
    var showCreate by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    // ページを切り替えたら先頭から見せる（スマホは足していくだけなので動かさない）
    LaunchedEffect(model.pagination.currentPage) {
        if (pagedLists) {
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }

    PullToRefreshBox(isRefreshing = model.refreshing, onRefresh = model::refresh, modifier = modifier.fillMaxSize()) {
        val list = model.playlists
        val failure = model.error
        // スマホは最後の 1 件が出たら次のページを足す
        @Composable
        fun LoadMoreAt(index: Int) {
            if (!pagedLists && index == list.orEmpty().lastIndex) {
                LaunchedEffect(list?.size) { model.loadMore() }
            }
        }
        when {
            failure != null && list == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failure, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { model.load(1) }) { Text(s.retry) }
            }
            list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            list.isEmpty() -> Message(s.noPlaylists, "", Modifier)
            else -> Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pagedLists) PageSwitcher(model)
                    Spacer(Modifier.weight(1f))
                    LayoutToggle(cards = settings.playlistCards, onChange = library::setPlaylistCards)
                }
                if (settings.playlistCards) {
                    LazyVerticalGrid(
                        GridCells.Adaptive(160.dp),
                        state = gridState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(list.size, key = { list[it].id }) {
                            PlaylistCard(library, list[it], model.reloads, onClick = { onOpen(list[it]) })
                            LoadMoreAt(it)
                        }
                        if (model.moreFailed) item(span = { GridItemSpan(maxLineSpan) }) { RetryMore(model) }
                    }
                } else {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(list.size, key = { list[it].id }) {
                            val playlist = list[it]
                            ListItem(
                                headlineContent = { Text(s.name(playlist)) },
                                supportingContent = { Text(s.worksCount(playlist.worksCount)) },
                                leadingContent = { Icon(playlist.icon(), contentDescription = null) },
                                modifier = Modifier.clickable { onOpen(playlist) },
                            )
                            LoadMoreAt(it)
                        }
                        if (model.moreFailed) item { RetryMore(model) }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { showCreate = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(s.newPlaylist) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (showCreate) {
        PlaylistNameDialog(
            title = s.newPlaylist,
            initial = "",
            confirm = s.create,
            onSubmit = { library.createPlaylist(it); model.load(1) },
            onDismiss = { showCreate = false },
        )
    }
}

/**
 * プレイリスト一覧の読み込み。スマホは下まで来たら次のページを足し、デスクトップはページを切り替える。
 * 読み込み中の要求は無視する（引っ張って更新・ページ送りが重なっても 1 本ずつ）。
 */
private class PlaylistsModel(private val library: Library, private val scope: CoroutineScope) {
    var playlists by mutableStateOf<List<Playlist>?>(null)
        private set
    var pagination by mutableStateOf(Pagination())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set

    /** 次のページの読み込みに失敗した。最後の 1 件はもう出ているので、スクロールしても読み直さない（末尾にやり直しを出す）。 */
    var moreFailed by mutableStateOf(false)
        private set

    /** 引っ張って更新した回数。そのとき Library が覚えたカバーを捨てるので、画面に残っているカードもこれで取り直す。 */
    var reloads by mutableStateOf(0)
        private set
    private var loading = false

    fun load(page: Int, append: Boolean = false) {
        if (loading || (append && !pagination.hasNext)) return
        loading = true
        scope.launch {
            try {
                val result = library.playlists(page)
                playlists = if (append) (playlists.orEmpty() + result.playlists).distinctBy { it.id } else result.playlists
                pagination = result.pagination
                error = null
                moreFailed = false
                if (refreshing) {
                    library.forgetPlaylistCovers()
                    reloads++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.toString()
                if (append) moreFailed = true
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    fun loadMore() = load(pagination.currentPage + 1, append = true)

    fun refresh() {
        if (loading) return
        refreshing = true
        load(1)
    }
}

/** スマホで次のページの読み込みに失敗したとき、一覧の末尾に出すやり直し。 */
@Composable
private fun RetryMore(model: PlaylistsModel) = Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    TextButton(onClick = model::loadMore) { Text(LocalStrings.current.retry) }
}

/** デスクトップのページ送り。 */
@Composable
private fun PageSwitcher(model: PlaylistsModel) {
    val s = LocalStrings.current
    val page = model.pagination.currentPage
    val pages = if (model.pagination.pageSize > 0) (model.pagination.totalCount + model.pagination.pageSize - 1) / model.pagination.pageSize else 1
    IconButton(onClick = { model.load(page - 1) }, enabled = page > 1) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = s.previousPage)
    }
    Text("$page / ${pages.coerceAtLeast(1)}", style = MaterialTheme.typography.bodyMedium)
    IconButton(onClick = { model.load(page + 1) }, enabled = model.pagination.hasNext) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = s.nextPage)
    }
}

/** リスト表示とカード表示の切り替え（設定に保存し、次に開いたときも同じ表示にする）。 */
@Composable
private fun LayoutToggle(cards: Boolean, onChange: (Boolean) -> Unit) {
    val s = LocalStrings.current
    Row {
        SingleChoiceSegmentedButtonRow {
            listOf(false to Icons.AutoMirrored.Filled.ViewList, true to Icons.Filled.GridView).forEachIndexed { index, (value, icon) ->
                SegmentedButton(
                    selected = cards == value,
                    onClick = { onChange(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    icon = {},
                ) { Icon(icon, contentDescription = if (value) s.cardView else s.listView) }
            }
        }
    }
}

/** 一番新しく追加された作品のカバーを顔にする。空のプレイリストや読めなかったときはアイコン。 */
@Composable
private fun PlaylistCard(library: Library, playlist: Playlist, reloads: Int, onClick: () -> Unit) {
    val s = LocalStrings.current
    val cover by produceState(library.cachedPlaylistCover(playlist), playlist.id, playlist.worksCount, reloads) {
        value = try {
            library.playlistCover(playlist)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value // 取り直せなかったら、出しているカバーのまま（まだ無ければアイコン）
        }
    }
    ElevatedCard(onClick = onClick) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            val url = cover
            if (url != null) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(playlist.icon(), contentDescription = null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.name(playlist), style = MaterialTheme.typography.titleMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(s.worksCount(playlist.worksCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** プレイリストの中身。ホームと同じ作品グリッドで、取得先だけプレイリストにする。上の欄でこの中から探せる。 */
@Composable
fun PlaylistScreen(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Column(modifier.fillMaxSize()) {
        WorkSearchField(
            model,
            LocalStrings.current.searchInPlaylist,
            onSearch = { focus.clearFocus(); model.search() },
            onClear = { model.keyword = ""; model.search() }, // 消したら全部の一覧に戻す
        )
        WorksGrid(model, onOpen)
    }
}

/** 検索結果から選んだ作品の追加先を選ぶ。押したプレイリストに 1 回の要求でまとめて追加し、[onAdded] を呼ぶ。 */
@Composable
fun AddToPlaylistDialog(library: Library, works: List<Work>, onDismiss: () -> Unit, onAdded: (Playlist) -> Unit) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            playlists = library.ownedPlaylists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }

    fun add(playlist: Playlist) {
        if (adding) return
        adding = true
        error = null
        scope.launch {
            try {
                library.addToPlaylist(playlist, works)
                onAdded(playlist)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                adding = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.addToPlaylist) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.selectedCount(works.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val list = playlists
                when {
                    list == null -> if (error == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    list.isEmpty() -> Text(s.noPlaylists)
                    else -> LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(list, key = { it.id }) { playlist ->
                            ListItem(
                                headlineContent = { Text(s.name(playlist), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(s.worksCount(playlist.worksCount)) },
                                leadingContent = { Icon(playlist.icon(), contentDescription = null) },
                                modifier = Modifier.clickable(enabled = !adding) { add(playlist) },
                            )
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}

/** 作品詳細から開く。チェックの付け外しでその場でプレイリストに追加・削除し、新規作成もできる。 */
@Composable
fun PlaylistPickerDialog(library: Library, work: Work, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        try {
            playlists = library.playlistsContaining(work)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }

    fun toggle(playlist: Playlist) {
        val before = playlists ?: return
        val include = !playlist.exist
        // 先に見た目を変え、失敗したら戻す
        playlists = before.map { if (it.id == playlist.id) it.copy(exist = include) else it }
        scope.launch {
            try {
                library.setInPlaylist(playlist, work, include)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playlists = before
                error = e.message ?: e.toString()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.addToPlaylist) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val list = playlists
                if (list == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(list, key = { it.id }) { playlist ->
                            Row(
                                Modifier.fillMaxWidth().clickable { toggle(playlist) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = playlist.exist, onCheckedChange = { toggle(playlist) })
                                Text(s.name(playlist))
                            }
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(s.newPlaylist) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            scope.launch {
                                try {
                                    library.createPlaylist(newName)
                                    newName = ""
                                    reload++
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    error = e.message ?: e.toString()
                                }
                            }
                        },
                    ) { Text(s.create) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
    )
}

/** 自分のプレイリストを開いているとき、画面の上に出す名前の変更と削除。 */
@Composable
fun PlaylistActions(library: Library, playlist: Playlist, onRenamed: (Playlist) -> Unit, onDeleted: () -> Unit) {
    val s = LocalStrings.current
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = s.rename) }
    IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, contentDescription = s.delete) }
    if (renaming) {
        PlaylistNameDialog(
            title = s.rename,
            initial = playlist.name,
            confirm = s.save,
            onSubmit = { onRenamed(library.renamePlaylist(playlist, it)) },
            onDismiss = { renaming = false },
        )
    }
    if (deleting) {
        DeleteDialog(
            s.deletePlaylistConfirm,
            onDelete = { library.deletePlaylist(playlist) },
            onDismiss = { deleting = false },
            onDeleted = onDeleted,
            failure = s.requestFailed,
        )
    }
}

/** プレイリストの名前を決める（新規作成と名前の変更）。終わるまで閉じず、失敗したらダイアログに残して知らせる。 */
@Composable
private fun PlaylistNameDialog(title: String, initial: String, confirm: String, onSubmit: suspend (String) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank() && name.trim() != initial,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            onSubmit(name)
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: e.toString()
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(s.cancel) } },
    )
}

@Composable
internal fun Message(title: String, detail: String, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) {
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

private fun Playlist.icon() = when (name) {
    Playlist.LIKED -> Icons.Filled.Favorite
    Playlist.MARKED -> Icons.Filled.Bookmark
    else -> Icons.AutoMirrored.Filled.QueueMusic
}
