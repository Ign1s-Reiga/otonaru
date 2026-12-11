package net.reiga7953.otonaru.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

    private val seen = mutableSetOf<Int>()
    private var appliedFilter = initialFilter
    private var page = 0
    private var job: kotlinx.coroutines.Job? = null

    /** 検索タブは何か検索するまで読み込まない（無駄な一覧の要求をしない）。 */
    var started by mutableStateOf(autoLoad)
        private set

    init {
        loadMore()
    }

    /** 設定のグローバルフィルターが変わったら一覧を取り直す。 */
    fun onFilterChanged(filter: String) {
        if (filter == appliedFilter) return
        appliedFilter = filter
        search()
    }

    fun search(order: Order = this.order) {
        started = true
        this.order = order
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
                val result = fetch(page + 1, order, keyword.ifBlank { null })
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
fun BrowseScreen(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        OrderChips(model)
        WorksGrid(model, onOpen)
    }
}

/** 検索タブ：検索欄 + 並び順 + 結果。何か検索するまでは案内だけ出す。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Column(modifier.fillMaxSize()) {
        Surface(
            shape = SearchBarDefaults.inputFieldShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            SearchBarDefaults.InputField(
                query = model.keyword,
                onQueryChange = { model.keyword = it },
                onSearch = { if (it.isNotBlank()) model.search() },
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text(s.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (model.keyword.isNotEmpty()) {
                        IconButton(onClick = { model.keyword = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = s.clearSearch)
                        }
                    }
                },
            )
        }
        if (model.started) {
            OrderChips(model)
            WorksGrid(model, onOpen)
        } else {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(s.searchWorks, style = MaterialTheme.typography.titleMedium)
                Text(s.searchHint, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** タグ・CV・サークルから開いた検索結果。条件は固定で、並び順だけ変えられる。 */
@Composable
fun SearchResultsScreen(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) =
    BrowseScreen(model, onOpen, modifier)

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

/** 作品カードのグリッド。末尾が見えたら次のページを読む。 */
@Composable
fun WorksGrid(model: BrowseModel, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(168.dp),
        state = model.grid,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(model.works, key = { it.id }) { WorkCard(it, onClick = { onOpen(it) }) }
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

@Composable
fun WorkCard(work: Work, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        AsyncImage(
            model = work.mainCoverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceVariant),
        )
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
