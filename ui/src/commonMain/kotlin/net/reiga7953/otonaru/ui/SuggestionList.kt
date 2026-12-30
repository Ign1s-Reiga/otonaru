package net.reiga7953.otonaru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Suggestion
import net.reiga7953.otonaru.shared.SuggestionKind

internal val SuggestionKind.icon: ImageVector
    get() = when (this) {
        SuggestionKind.TAG -> Icons.Filled.Tag
        SuggestionKind.CIRCLE -> Icons.Filled.Groups
        SuggestionKind.VA -> Icons.Filled.Mic
    }

/** 入力が止まってから候補を探す（打つたびに全件を見ないように）。[enabled] でない（欄が選ばれていない）ときは出さない。 */
@Composable
fun rememberSuggestions(library: Library, text: String, enabled: Boolean): List<Suggestion> =
    produceState(emptyList(), library, text, enabled) {
        value = if (!enabled) emptyList() else {
            delay(150)
            library.suggestions(text)
        }
    }.value

/** 検索欄・フィルター欄の下に出す候補（タグ・サークル・声優と作品数）。押すと、その候補で置き換えた欄の中身を [onPick] に渡す。 */
@Composable
fun SuggestionList(suggestions: List<Suggestion>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
        Column {
            suggestions.forEach { suggestion ->
                ListItem(
                    headlineContent = { Text(suggestion.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(s.worksCount(suggestion.count)) },
                    leadingContent = {
                        val kind = when (suggestion.kind) {
                            SuggestionKind.TAG -> s.tag
                            SuggestionKind.CIRCLE -> s.circle
                            SuggestionKind.VA -> s.voiceActors
                        }
                        Icon(suggestion.kind.icon, contentDescription = kind)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onPick(suggestion.text) },
                )
            }
        }
    }
}
