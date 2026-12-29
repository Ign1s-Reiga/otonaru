package net.reiga7953.otonaru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Suggestion
import net.reiga7953.otonaru.shared.SuggestionKind

/** 開いた検索結果の題名。作品ページのサークル・CV・タグから開いたときと同じ。 */
internal val Suggestion.title: String
    get() = when (kind) {
        SuggestionKind.CIRCLE -> label
        SuggestionKind.VA -> "CV: $label"
        SuggestionKind.TAG -> "#$label"
    }

/** サークル・タグ・声優の一覧の状態。検索結果から戻っても絞り込みとスクロール位置が残るよう、画面の外で持つ。 */
class NamesModel(val kind: SuggestionKind) {
    var filter by mutableStateOf("")
    var names by mutableStateOf<List<Suggestion>?>(null)
    val grid = LazyGridState()
}

/** サークル・タグ・声優の一覧（サイトと同じく作品数の多い順）。上の欄で絞り込め、押すとその作品を探す。 */
@Composable
fun NamesScreen(library: Library, model: NamesModel, onOpen: (Suggestion) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val focus = LocalFocusManager.current
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(model, model.filter, attempt) {
        if (model.names != null) delay(150) // 打つたびに全件を見ないように
        error = null
        try {
            val names = library.names(model.kind, model.filter)
            // 戻ってきたときは同じ中身なので、スクロール位置を動かさない
            if (names != model.names) {
                model.names = names
                model.grid.requestScrollToItem(0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }
    Column(modifier.fillMaxSize()) {
        WorkSearchField(
            model.filter,
            onChange = { model.filter = it },
            s.filterNames,
            onSearch = { focus.clearFocus() },
            onClear = { model.filter = "" },
        )
        val names = model.names
        val failure = error
        when {
            !names.isNullOrEmpty() -> LazyVerticalGrid(GridCells.Adaptive(280.dp), state = model.grid) {
                items(names) { name ->
                    ListItem(
                        headlineContent = { Text(name.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Text(s.worksCount(name.count)) },
                        modifier = Modifier.clickable { onOpen(name) },
                    )
                }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    names != null -> Text(s.noMatches, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    failure != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(failure, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { attempt++ }) { Text(s.retry) }
                    }
                    else -> CircularProgressIndicator()
                }
            }
        }
    }
}
