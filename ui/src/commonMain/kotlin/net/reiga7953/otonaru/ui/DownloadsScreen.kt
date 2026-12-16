package net.reiga7953.otonaru.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.background
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Work
import coil3.compose.AsyncImage

/** 端末にダウンロードした作品。ローカルサーバーを設定していれば、その作品の一覧（[local]）にも切り替えられる。 */
@Composable
fun DownloadsScreen(actions: WorkActions, local: BrowseModel, showLocal: Boolean, onShowLocal: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val settings by actions.library.settings.collectAsState()
    if (settings.localServer.isEmpty()) {
        SavedWorks(actions.library, actions.open, modifier)
        return
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow {
                listOf(false to s.thisDevice, true to s.localServer).forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = showLocal == value,
                        onClick = { onShowLocal(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.weight(1f))
            if (showLocal) IconButton(onClick = { local.search() }) { Icon(Icons.Filled.Refresh, contentDescription = s.reload) }
        }
        if (showLocal) {
            LaunchedEffect(local) { if (!local.started) local.search() }
            WorksPane(local, actions, playlists = false)
        } else {
            SavedWorks(actions.library, actions.open)
        }
    }
}

@Composable
private fun SavedWorks(library: Library, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    val progress by library.progress.collectAsState()
    val deletions by library.deletions.collectAsState()
    // キューの増減（開始・完了）と削除のときだけディスクを読み直す
    val works = remember(progress.keys, deletions) { library.downloadedWorks() }
    var deleting by remember { mutableStateOf<Work?>(null) }
    deleting?.let { work -> DeleteDialog(LocalStrings.current.deleteWorkConfirm, { library.deleteWork(work) }, onDismiss = { deleting = null }) }

    if (works.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(LocalStrings.current.noDownloads, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(works, key = { it.key }) { work ->
            ListItem(
                headlineContent = { Text(work.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(work.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = {
                    AsyncImage(
                        model = work.thumbnailCoverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                },
                trailingContent = {
                    IconButton(onClick = { deleting = work }) { Icon(Icons.Outlined.Delete, contentDescription = LocalStrings.current.delete) }
                },
                modifier = Modifier.clickable { onOpen(work) },
            )
        }
    }
}

/** 削除の確認。失敗（Windows で再生中のファイルなど）はダイアログに残して [failure] で知らせる。 */
@Composable
internal fun DeleteDialog(
    message: String,
    onDelete: suspend () -> Unit,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit = {},
    failure: String = LocalStrings.current.deleteFailed,
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() }, // 閉じると途中で取り消されてしまう
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message)
                if (failed) Text(failure, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            // 作品の削除はダウンロードが止まるのを待つので、その間は押せなくする
            TextButton(enabled = !deleting, onClick = {
                deleting = true
                scope.launch {
                    try {
                        onDelete()
                        onDismiss()
                        onDeleted()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        deleting = false
                    }
                }
            }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !deleting) { Text(s.cancel) } },
    )
}
