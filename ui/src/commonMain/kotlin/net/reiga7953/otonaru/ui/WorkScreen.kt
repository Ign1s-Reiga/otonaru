package net.reiga7953.otonaru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.ListenProgress
import net.reiga7953.otonaru.shared.Track
import net.reiga7953.otonaru.shared.Work
import net.reiga7953.otonaru.shared.crumbs
import net.reiga7953.otonaru.shared.folder
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun WorkScreen(
    work: Work,
    library: Library,
    player: AudioPlayer,
    state: PlayerState,
    modifier: Modifier = Modifier,
    /** タグ・CV・サークルを押したとき。title は画面上部の表示、keyword は検索条件。 */
    onSearch: (title: String, keyword: String) -> Unit,
) {
    var tracks by remember(work.id) { mutableStateOf<List<Track>?>(null) }
    var error by remember(work.id) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(work.id, attempt) {
        error = null
        try {
            tracks = library.tracks(work)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }
    val progress by library.progress.collectAsState()
    val settings by library.settings.collectAsState()
    var showPlaylists by remember { mutableStateOf(false) }
    val s = LocalStrings.current
    if (showPlaylists) PlaylistPickerDialog(library, work, onDismiss = { showPlaylists = false })

    // 視聴進捗（ログイン中だけ）。サイトと同じく作品情報を取り直して、今の進捗と評価・感想を得る
    val scope = rememberCoroutineScope()
    var review by remember(work.id) { mutableStateOf<Work?>(null) }
    var progressError by remember(work.id) { mutableStateOf<String?>(null) }
    var progressMenu by remember(work.id) { mutableStateOf(false) }
    var reviewLoading by remember(work.id) { mutableStateOf(false) }
    // 失敗はボタンの下に出す。読めていなくてもボタンは押せて、押せば読み直す（読んでいる間だけ押せない）
    suspend fun loadReview(): Boolean = try {
        reviewLoading = true
        review = library.review(work)
        progressError = null
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        progressError = s.progressLoadFailed
        false
    } finally {
        reviewLoading = false
    }
    LaunchedEffect(work.id, settings.userName) {
        review = null
        progressError = null
        if (settings.userName != null) loadReview()
    }
    fun openProgressMenu() {
        if (review != null) progressMenu = true else if (!reviewLoading) scope.launch { progressMenu = loadReview() }
    }
    fun setProgress(progress: ListenProgress) {
        val current = review ?: return
        scope.launch {
            try {
                review = library.setProgress(current, progress)
                progressError = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                progressError = s.progressSaveFailed
            }
        }
    }

    val list = tracks
    val deletions by library.deletions.collectAsState()
    // ダウンロードの完了（progress から外れる）と削除のときだけディスクを見直す
    val downloaded = remember(list, progress.keys, deletions) {
        list.orEmpty().filter { library.localPath(work, it) != null }.mapTo(HashSet()) { it.id }
    }
    // 作品のフォルダー階層をたどる。戻る操作は、作品を閉じる前にまず上のフォルダーへ
    var path by remember(work.id) { mutableStateOf("") }
    val folder = list?.folder(path)
    PlatformBackHandler(enabled = folder?.parent != null) { path = folder?.parent.orEmpty() }
    // キューは再生前に作るので、後でダウンロードを消しても流せるよう配信 URL を添える。
    // 再生中のファイルを読み直すときに同じ中身になるよう、軽量版ではなく元の音質の URL にする
    fun play(queue: List<Track>, index: Int) = player.play(queue.map { track ->
        val fallback = track.streamUrl.takeIf { library.localPath(work, track) != null }
        QueueItem(track.id, track.title, work.name, work.mainCoverUrl, library.playbackUri(work, track), fallback)
    }, index)
    // トラック一覧が届いたら出すボタン。幅が広いときはヘッダーの中（タグの下）、狭いときはヘッダーの下に置く
    val actions: (@Composable () -> Unit)? = if (list == null) null else {
        {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 開いているフォルダーの音声を流す（フォルダーしか無い階層では作品全体）
                    Button(onClick = { play(folder?.tracks.orEmpty().ifEmpty { list }, 0) }, enabled = list.isNotEmpty()) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Text(s.play)
                    }
                    OutlinedButton(onClick = { library.download(work, list) }, enabled = list.isNotEmpty()) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Text(s.downloadAll)
                    }
                    if (settings.userName != null) {
                        OutlinedButton(onClick = { showPlaylists = true }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
                            Text(s.addToPlaylist)
                        }
                        Box {
                            OutlinedButton(onClick = ::openProgressMenu, enabled = !reviewLoading) {
                                Icon(Icons.Filled.Headphones, contentDescription = null)
                                Text(review?.listenProgress?.let { s.label(it) } ?: s.progress)
                            }
                            DropdownMenu(expanded = progressMenu, onDismissRequest = { progressMenu = false }) {
                                ListenProgress.entries.forEach { progress ->
                                    DropdownMenuItem(
                                        text = { Text(s.label(progress)) },
                                        onClick = { progressMenu = false; setProgress(progress) },
                                        leadingIcon = { if (review?.listenProgress == progress) Icon(Icons.Filled.Check, contentDescription = null) },
                                    )
                                }
                            }
                        }
                    }
                }
                progressError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_WIDTH
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { WorkHeader(work, onSearch, wide, actions) }
            val failure = error
            when {
                list != null && folder != null -> {
                    if (!wide && actions != null) item { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { actions() } }
                    item(key = "crumbs") {
                        // 見出しの横に今いるフォルダーまでの道筋を出し、押した階層へ戻る。長いときは右端（今いる階層）を見せる
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MinHeight).horizontalScroll(rememberScrollState(), reverseScrolling = true).padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Crumb(s.tracks, current = path.isEmpty()) { path = "" }
                            crumbs(path).forEach { crumb ->
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Crumb(crumb.substringAfterLast('/'), current = crumb == path) { path = crumb }
                            }
                        }
                    }
                    items(folder.folders, key = { "folder:$it" }) { name ->
                        ListItem(
                            headlineContent = { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.clickable { path = folder.child(name) },
                        )
                    }
                    itemsIndexed(folder.tracks, key = { _, t -> t.id }) { index, track ->
                        val playing = state.item?.id == track.id
                        ListItem(
                            headlineContent = { Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(formatTime((track.duration * 1000).toLong()), maxLines = 1)
                            },
                            leadingContent = {
                                Icon(
                                    if (playing) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                                    contentDescription = if (playing) s.nowPlaying else null,
                                    tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingContent = {
                                DownloadState(
                                    value = progress[track.id],
                                    downloaded = track.id in downloaded,
                                    onDownload = { library.download(work, listOf(track)) },
                                    onDelete = { library.deleteDownload(work, track) },
                                )
                            },
                            colors = if (playing) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else ListItemDefaults.colors(),
                            modifier = Modifier.clickable { play(folder.tracks, index) },
                        )
                    }
                }
                failure != null -> item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(failure, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { attempt++ }) { Text(s.retry) }
                    }
                }
                else -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
    }
}

/** これ以上の幅（デスクトップ・タブレット）では、タイトル・詳細・タグ・ボタンをサムネイルの右に並べる。 */
private val WIDE_WIDTH = 720.dp
private val WIDE_COVER_WIDTH = 360.dp

@Composable
private fun WorkHeader(work: Work, onSearch: (String, String) -> Unit, wide: Boolean, actions: (@Composable () -> Unit)?) {
    Box(Modifier.padding(16.dp)) {
        val cover = @Composable { modifier: Modifier ->
            AsyncImage(
                model = work.mainCoverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier.aspectRatio(4f / 3f).clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                cover(Modifier.width(WIDE_COVER_WIDTH))
                // ボタンの下端をカバー（4:3）の下端にそろえる。情報が多くカバーより高いときは、タグのすぐ下に続ける
                Column(
                    Modifier.weight(1f).heightIn(min = WIDE_COVER_WIDTH * 3 / 4),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    WorkInfo(work, onSearch)
                    // ボタンは押しやすさのため上下に 4dp の余白を持つので、その分下げて見た目の下端をカバーにそろえる
                    if (actions != null) Box(Modifier.padding(top = 16.dp).offset(y = 4.dp)) { actions() }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cover(Modifier.widthIn(max = 480.dp).fillMaxWidth())
                WorkInfo(work, onSearch)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkInfo(work: Work, onSearch: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val language = s.language
    var showDetails by remember { mutableStateOf(false) }
    if (showDetails) WorkDetailsDialog(work, onDismiss = { showDetails = false })
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(work.title, style = MaterialTheme.typography.titleLarge)
        val details = listOfNotNull(
            work.releaseDate.ifBlank { null },
            work.duration?.let { formatTime(it * 1000L) },
            work.price.takeIf { it > 0 }?.let { "$it JPY" },
        )
        if (details.isNotEmpty()) {
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // サイトの作品ページと同じく年齢指定・字幕・他の言語版を出す。評価・販売数・DLsite へのリンクなどは「作品詳細」に
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            s.age(work.ageCategory)?.let { InfoLabel(it) }
            if (work.hasSubtitle) InfoLabel(s.subtitles)
            work.otherEditions.forEach { edition ->
                AssistChip(
                    onClick = { onSearch(edition.lang, edition.sourceId) },
                    label = { Text(edition.lang) },
                    leadingIcon = { Icon(Icons.Filled.Translate, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
            AssistChip(
                onClick = { showDetails = true },
                label = { Text(s.workDetails) },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
            )
        }
        // サークル・CV・タグはサイトの検索構文（$circle:名前$ など）で絞り込む
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (work.name.isNotBlank()) {
                AssistChip(
                    onClick = { onSearch(work.name, "\$circle:${work.name}\$") },
                    label = { Text(work.name) },
                    leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
            work.vas.forEach { va ->
                AssistChip(
                    onClick = { onSearch("CV: ${va.name}", "\$va:${va.name}\$") },
                    label = { Text(va.name) },
                    leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            work.tags.forEach { tag ->
                val label = tag.label(language)
                SuggestionChip(onClick = { onSearch("#$label", "\$tag:${tag.name}\$") }, label = { Text(label) })
            }
        }
    }
}

/** 押せない小さな札（年齢指定・字幕あり）。 */
@Composable
private fun InfoLabel(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

private fun Strings.age(category: String): String? = when (category) {
    "general" -> ageGeneral
    "r15" -> ageR15
    "adult" -> ageAdult
    else -> null
}

/** サイトの作品ページにある情報をすべて見せるダイアログ。DLsite の作品ページも開ける。 */
@Composable
private fun WorkDetailsDialog(work: Work, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.workDetails) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(work.title, style = MaterialTheme.typography.titleMedium)
                listOf(
                    s.workNumber to work.sourceId,
                    s.circle to work.name,
                    s.voiceActors to work.vaNames,
                    s.releaseDate to work.releaseDate,
                    s.addedDate to work.createDate,
                    s.durationLabel to work.duration?.let { formatTime(it * 1000L) }.orEmpty(),
                    s.priceLabel to (if (work.price > 0) "${work.price} JPY" else ""),
                    s.sales to work.dlCount.toString(),
                    s.reviewCount to work.reviewCount.toString(),
                    s.ageRating to s.age(work.ageCategory).orEmpty(),
                    s.subtitleLabel to (if (work.hasSubtitle) s.yes else s.no),
                    s.otherLanguages to work.otherEditions.joinToString("\n") { "${it.lang}（${it.sourceId}）" },
                    s.ratingLabel to (if (work.rateCount > 0) "★ ${work.rating}（${work.rateCount}）" else ""),
                ).filter { it.second.isNotBlank() }.forEach { (label, value) -> DetailRow(label, value) }
                // 星ごとの人数（サイトの評価の内訳と同じ）
                work.rateCountDetail.sortedByDescending { it.point }.forEach { rate ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${rate.point}★", Modifier.width(32.dp), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { rate.ratio / 100f }, Modifier.weight(1f))
                        Text(rate.count.toString(), Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                    }
                }
            }
        },
        confirmButton = {
            work.dlsiteUrl?.let { url -> TextButton(onClick = { uriHandler.openUri(url) }) { Text(s.openDlsite) } }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Crumb(title: String, current: Boolean, onClick: () -> Unit) {
    val style = MaterialTheme.typography.titleSmall
    if (current) Text(title, Modifier.padding(ButtonDefaults.TextButtonContentPadding), style = style, maxLines = 1)
    else TextButton(onClick = onClick) { Text(title, style = style, maxLines = 1) }
}

@Composable
private fun DownloadState(value: Float?, downloaded: Boolean, onDownload: () -> Unit, onDelete: () -> Unit) {
    val s = LocalStrings.current
    var confirm by remember { mutableStateOf(false) }
    if (confirm) DeleteDialog(s.deleteDownloadConfirm, onDelete, onDismiss = { confirm = false })
    when {
        value != null && value >= 0f -> CircularProgressIndicator(progress = { value }, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        downloaded -> IconButton(onClick = { confirm = true }) {
            Icon(Icons.Filled.DownloadDone, contentDescription = s.delete, tint = MaterialTheme.colorScheme.primary)
        }
        else -> IconButton(onClick = onDownload) {
            if (value != null) Icon(Icons.Filled.ErrorOutline, contentDescription = s.downloadFailed, tint = MaterialTheme.colorScheme.error)
            else Icon(Icons.Filled.Download, contentDescription = s.download)
        }
    }
}
