package net.reiga7953.otonaru.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Track
import net.reiga7953.otonaru.shared.Work

/** 作品カードからできる操作。どの一覧のカードでも同じものを使う。[notify] は画面下のスナックバー。 */
class WorkActions(
    val library: Library,
    val open: (Work) -> Unit,
    val play: (Work) -> Unit,
    val download: (Work) -> Unit,
    val downloadToServer: (Work) -> Unit,
    val notify: (String) -> Unit,
)

/** カードの長押しか右クリックで出すメニュー。[onAdd] と [onSelect] はプレイリストを使えるときだけ渡す。 */
@Composable
internal fun WorkMenu(work: Work, actions: WorkActions, expanded: Boolean, onDismiss: () -> Unit, onAdd: (() -> Unit)?, onSelect: (() -> Unit)?) {
    val s = LocalStrings.current

    @Composable
    fun Action(label: String, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label) },
        onClick = { onDismiss(); onClick() },
        leadingIcon = { Icon(icon, contentDescription = null) },
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Action(s.play, Icons.Filled.PlayArrow) { actions.play(work) }
        Action(s.downloadAll, Icons.Filled.Download) { actions.download(work) }
        if (actions.library.canDownloadToServer(work)) Action(s.downloadToServer, Icons.Filled.Dns) { actions.downloadToServer(work) }
        if (onAdd != null) Action(s.addToPlaylist, Icons.AutoMirrored.Filled.PlaylistAdd, onAdd)
        if (onSelect != null) Action(s.select, Icons.Filled.Checklist, onSelect)
    }
}

/** [work] をローカルサーバーにダウンロードさせられるか。まだ分からなければ、画面に出たときに確かめ直す。 */
@Composable
internal fun Library.canDownloadToServer(work: Work): Boolean {
    val settings by settings.collectAsState()
    val server by downloadServer.collectAsState()
    LaunchedEffect(settings.localServer) { checkDownloadServer() }
    return !work.local && server == settings.localServer
}

/**
 * [tracks] を流す再生キュー。キューは再生前に作るので、後でダウンロードを消しても流せるよう配信 URL を添える。
 * 再生中のファイルを読み直すときに同じ中身になるよう、軽量版ではなく元の音質の URL にする。
 */
internal fun Library.queue(work: Work, tracks: List<Track>): List<QueueItem> = tracks.map { track ->
    val fallback = track.streamUrl.takeIf { localPath(work, track) != null }
    QueueItem(track.id, track.title, work.name, work.mainCoverUrl, playbackUri(work, track), fallback, work.key)
}
