package net.reiga7953.otonaru.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.reiga7953.otonaru.shared.Order
import net.reiga7953.otonaru.shared.SuggestionKind
import net.reiga7953.otonaru.shared.Work
import net.reiga7953.otonaru.shared.WorksPage
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ページ送りする作品一覧の状態。詳細画面から戻ってもリストとスクロール位置が残るよう、画面の外で持つ。
 * ホーム（検索・並び順）とプレイリストの中身で共用し、取得方法だけ [fetch] で差し替える。
 */
class BrowseModel(
    private val scope: CoroutineScope,
    initialFilter: String = "",
    autoLoad: Boolean = true,
    private val fetch: suspend (page: Int, order: Order, keyword: String?) -> WorksPage,
) {
    var keyword by mutableStateOf("")
    var order by mutableStateOf(Order.NEWEST)
        private set
    val works = mutableStateListOf<Work>()
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasNext by mutableStateOf(true)
        private set
    val grid = LazyGridState()

    /** 検索したときの [keyword]。打ちかけの文字で次のページを読まないよう、欄の中身とは別に持つ。 */
    private var query: String? = null
    private val seen = mutableSetOf<Int>()
    private var appliedFilter = initialFilter
    private var page = 0
    private var job: kotlinx.coroutines.Job? = null

    /** 検索タブは何か検索するまで読み込まない（無駄な一覧の要求をしない）。 */
    var started by mutableStateOf(autoLoad)
        private set

    /** プレイリストにまとめて追加する作品（選んだ順）。null は選んでいないとき。検索し直しても残し、別の検索結果からも足せる。 */
    var selection by mutableStateOf<List<Work>?>(null)
        private set

    fun startSelecting() {
        selection = emptyList()
    }

    fun stopSelecting() {
        selection = null
    }

    /** 選んでいなければ、この作品を選んで選び始める。 */
    fun toggleSelected(work: Work) {
        val current = selection.orEmpty()
        selection = if (current.any { it.id == work.id }) current.filter { it.id != work.id } else current + work
    }

    init {
        loadMore()
    }

    /** 設定のグローバルフィルターが変わったら一覧を取り直す。まだ検索していない検索タブは、そのまま案内を出しておく。 */
    fun onFilterChanged(filter: String) {
        if (filter == appliedFilter) return
        appliedFilter = filter
        if (started) search()
    }

    /** 検索をやめて、検索する前の画面に戻す。 */
    fun clear() {
        keyword = ""
        started = false
        job?.cancel()
    }

    fun search(order: Order = this.order) {
        started = true
        this.order = order
        query = keyword.ifBlank { null }
        job?.cancel()
        works.clear(); seen.clear()
        page = 0; hasNext = true; error = null; loading = false
        grid.requestScrollToItem(0)
        loadMore()
    }

    fun loadMore() {
        if (!started || loading || !hasNext) return
        loading = true
        error = null
        job = scope.launch {
            try {
                val result = fetch(page + 1, order, query)
                // 新着が増えるとページ境界がずれて重複するので弾く（LazyGrid の key 重複も防ぐ）
                works += result.works.filter { seen.add(it.id) }
                page = result.pagination.currentPage
                hasNext = result.pagination.hasNext
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                if (isActive) loading = false
            }
        }
    }
}

/** ホーム：並び順と一覧だけ。検索は検索タブ（[SearchScreen]）で行う。 */
@Composable
fun BrowseScreen(model: BrowseModel, actions: WorkActions, modifier: Modifier = Modifier) =
    WorksPane(model, actions, modifier) { OrderChips(model) }

/** 検索タブ：検索欄 + 並び順 + 結果。検索していないとき（欄を空にしたときも）は、サークルなどの一覧とランダム再生への入口を出す。 */
@Composable
fun SearchScreen(
    model: BrowseModel,
    actions: WorkActions,
    onNames: (SuggestionKind) -> Unit,
    onRandom: () -> Unit,
    pickingRandom: Boolean,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    var fieldFocused by remember { mutableStateOf(false) }
    val suggestions = rememberSuggestions(actions.library, model.keyword, fieldFocused)
    val focus = LocalFocusManager.current
    // 検索したら欄から離れ、結果の上に出ている候補を閉じる
    fun search() {
        focus.clearFocus()
        if (model.keyword.isNotBlank()) model.search()
    }
    Column(modifier.fillMaxSize()) {
        WorkSearchField(
            model.keyword,
            onChange = { if (it.isEmpty()) model.clear() else model.keyword = it },
            s.searchPlaceholder,
            onSearch = { search() },
            onClear = model::clear,
            modifier = Modifier.onFocusChanged { fieldFocused = it.isFocused },
        )
        Box(Modifier.weight(1f)) {
            if (model.started) {
                WorksPane(model, actions) { OrderChips(model) }
            } else {
                SearchHome(onNames, onRandom, pickingRandom)
            }
            // 候補を選んだら、そのまま検索する
            if (suggestions.isNotEmpty()) {
                SuggestionList(
                    suggestions,
                    onPick = { model.keyword = it.trimEnd(); search() },
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** サイトのサイドバーにある、サークル・タグ・声優の一覧とランダム再生。[pickingRandom] は作品を選んでいる間。 */
@Composable
private fun SearchHome(onNames: (SuggestionKind) -> Unit, onRandom: () -> Unit, pickingRandom: Boolean) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        listOf(SuggestionKind.CIRCLE, SuggestionKind.TAG, SuggestionKind.VA).forEach { kind ->
            ListItem(
                headlineContent = { Text(s.label(kind)) },
                leadingContent = { Icon(kind.icon, contentDescription = null) },
                modifier = Modifier.clickable { onNames(kind) },
            )
        }
        ListItem(
            headlineContent = { Text(s.randomPlay) },
            leadingContent = { Icon(Icons.Filled.Shuffle, contentDescription = null) },
            trailingContent = if (pickingRandom) ({ CircularProgressIndicator(Modifier.size(24.dp)) }) else null,
            modifier = Modifier.clickable(enabled = !pickingRandom, onClick = onRandom),
        )
    }
}

/**
 * 作品の一覧。[header]（並び順など）の下にカードを並べる。カードは長押しか右クリックでメニューを出す。
 * ログイン中は作品を選んでプレイリストにまとめて追加でき、選んでいる間は [header] の代わりに選択バーを出す。
 * asmr.one のプレイリストに入れられない一覧（ローカルサーバー）では [playlists] を false にする。
 */
@Composable
fun WorksPane(
    model: BrowseModel,
    actions: WorkActions,
    modifier: Modifier = Modifier,
    playlists: Boolean = true,
    header: @Composable () -> Unit = {},
) {
    val s = LocalStrings.current
    val settings by actions.library.settings.collectAsState()
    val canAdd = playlists && settings.userName != null
    val selection = model.selection
    var addingSelection by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<Work?>(null) }
    LaunchedEffect(canAdd) { if (!canAdd) model.stopSelecting() }
    PlatformBackHandler(enabled = selection != null) { model.stopSelecting() }
    adding?.let { PlaylistPickerDialog(actions.library, it, onDismiss = { adding = null }) }
    if (addingSelection && selection != null) {
        AddToPlaylistDialog(
            actions.library,
            selection,
            onDismiss = { addingSelection = false },
            onAdded = { playlist ->
                addingSelection = false
                model.stopSelecting()
                actions.notify(s.addedToPlaylist(selection.size, s.name(playlist)))
            },
        )
    }
    Column(modifier.fillMaxSize()) {
        if (selection != null) {
            SelectionBar(selection.size, onCancel = model::stopSelecting, onAdd = { addingSelection = true })
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { header() }
                if (canAdd) {
                    TextButton(onClick = model::startSelecting, Modifier.padding(end = 8.dp)) {
                        Icon(Icons.Filled.Checklist, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.select)
                    }
                }
            }
        }
        WorksGrid(model, actions, onAdd = if (canAdd) ({ adding = it }) else null)
    }
}

/** 検索欄（検索タブ・プレイリストの中・サークルなどの一覧で共用）。[modifier] は入力欄に付く。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkSearchField(
    text: String,
    onChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = SearchBarDefaults.inputFieldShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        SearchBarDefaults.InputField(
            query = text,
            onQueryChange = onChange,
            onSearch = { onSearch() },
            expanded = false,
            onExpandedChange = {},
            modifier = modifier,
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.Close, contentDescription = LocalStrings.current.clearSearch)
                    }
                }
            },
        )
    }
}

/** 選んでいる間、並び順の代わりに出す。件数と、追加・やめる。 */
@Composable
private fun SelectionBar(count: Int, onCancel: () -> Unit, onAdd: () -> Unit) {
    val s = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = s.cancel) }
        Text(s.selectedCount(count), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Button(onClick = onAdd, enabled = count > 0) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(s.addToPlaylist)
        }
    }
}

/** タグ・CV・サークルから開いた検索結果。条件は固定で、並び順だけ変えられる。 */
@Composable
fun SearchResultsScreen(model: BrowseModel, actions: WorkActions, modifier: Modifier = Modifier) =
    BrowseScreen(model, actions, modifier)

@Composable
private fun OrderChips(model: BrowseModel) {
    val s = LocalStrings.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Order.entries.forEach { order ->
            FilterChip(selected = model.order == order, onClick = { model.search(order) }, label = { Text(s.label(order)) })
        }
    }
}

/** 作品カードのグリッド。末尾が見えたら次のページを読む。選んでいる間は、押すと開かずに選ぶ。[onAdd] はプレイリストを使えるときだけ渡す。 */
@Composable
private fun WorksGrid(model: BrowseModel, actions: WorkActions, onAdd: ((Work) -> Unit)?) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(168.dp),
        state = model.grid,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(model.works, key = { it.id }) { work ->
            val selection = model.selection
            var menu by remember { mutableStateOf(false) }
            Box {
                WorkCard(
                    work,
                    onClick = { if (selection != null) model.toggleSelected(work) else actions.open(work) },
                    onMenu = { if (selection != null) model.toggleSelected(work) else menu = true },
                    selected = selection?.any { it.id == work.id },
                )
                WorkMenu(
                    work,
                    actions,
                    expanded = menu,
                    onDismiss = { menu = false },
                    onAdd = onAdd?.let { { it(work) } },
                    onSelect = if (onAdd != null) ({ model.toggleSelected(work) }) else null,
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Footer(model) }
    }
}

@Composable
private fun Footer(model: BrowseModel) {
    val s = LocalStrings.current
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        val error = model.error
        when {
            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = model::loadMore) { Text(s.retry) }
            }
            model.loading -> CircularProgressIndicator()
            // フッターが画面に入ったら次のページを読む
            model.hasNext -> LaunchedEffect(model.works.size) { model.loadMore() }
            model.works.isEmpty() -> Text(s.noWorks, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** [onMenu] は長押しか右クリック。[selected] は選んでいる間だけ true / false で、右上に印を出す（null は選んでいないとき）。 */
@Composable
fun WorkCard(work: Work, onClick: () -> Unit, onMenu: () -> Unit, selected: Boolean? = null) {
    val currentOnMenu by rememberUpdatedState(onMenu)
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected == true) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.clip(CardDefaults.shape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // 右クリック。下の combinedClickable が普通のクリックとして扱わないよう、先に受け取って消費する
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            currentOnMenu()
                        }
                    }
                }
            }
            .combinedClickable(onClick = onClick, onLongClickLabel = LocalStrings.current.quickActions, onLongClick = onMenu)
            .semantics { if (selected != null) this.selected = selected },
    ) {
        Box {
            AsyncImage(
                model = work.mainCoverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (selected != null) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        }
        Column(Modifier.padding(12.dp)) {
            Text(work.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                work.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (work.rating > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, contentDescription = LocalStrings.current.rating, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                    Text(" ${work.rating}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
