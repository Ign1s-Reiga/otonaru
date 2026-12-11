package net.reiga7953.otonaru.ui

import androidx.compose.foundation.clickable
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
@Composable
fun PlaylistsScreen(library: Library, onOpen: (Playlist) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val settings by library.settings.collectAsState()
    if (settings.userName == null) {
        Message(s.loginRequired, s.loginRequiredHint, modifier)
        return
    }

    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }
    LaunchedEffect(settings.userName, reload) {
        error = null
        try {
            playlists = library.playlists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }

    Box(modifier.fillMaxSize()) {
        val list = playlists
        val failure = error
        when {
            failure != null && list == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failure, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { reload++ }) { Text(s.retry) }
            }
            list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            list.isEmpty() -> Message(s.noPlaylists, "", Modifier)
            else -> Column {
                LayoutToggle(cards = settings.playlistCards, onChange = library::setPlaylistCards)
                if (settings.playlistCards) {
                    LazyVerticalGrid(
                        GridCells.Adaptive(160.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(list.size, key = { list[it].id }) { PlaylistCard(list[it], onClick = { onOpen(list[it]) }) }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(list, key = { it.id }) { playlist ->
                            ListItem(
                                headlineContent = { Text(s.name(playlist)) },
                                supportingContent = { Text(s.worksCount(playlist.worksCount)) },
                                leadingContent = { Icon(playlist.icon(), contentDescription = null) },
                                modifier = Modifier.clickable { onOpen(playlist) },
                            )
                        }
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

    if (showCreate) CreatePlaylistDialog(library, onCreated = { reload++ }, onDismiss = { showCreate = false })
}

/** リスト表示とカード表示の切り替え（設定に保存し、次に開いたときも同じ表示にする）。 */
@Composable
private fun LayoutToggle(cards: Boolean, onChange: (Boolean) -> Unit) {
    val s = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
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

@Composable
private fun PlaylistCard(playlist: Playlist, onClick: () -> Unit) {
    val s = LocalStrings.current
    ElevatedCard(onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(playlist.icon(), contentDescription = null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Text(s.name(playlist), style = MaterialTheme.typography.titleMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(s.worksCount(playlist.worksCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** プレイリストの中身。ホームと同じ作品グリッドで、取得先だけプレイリストにする。 */
@Composable
fun PlaylistScreen(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) =
    WorksGrid(model, onOpen, modifier.fillMaxSize())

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

@Composable
private fun CreatePlaylistDialog(library: Library, onCreated: () -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(s.newPlaylist) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            library.createPlaylist(name)
                            onCreated()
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
            ) { Text(s.create) }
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
