package net.reiga7953.otonaru.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.ListenProgress
import net.reiga7953.otonaru.shared.Work

/** asmr.one の視聴進捗ごとの作品一覧（サイトのお気に入り → 進捗と同じ）。未ログインならログインを促す。 */
@Composable
fun HistoryScreen(library: Library, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val settings by library.settings.collectAsState()
    if (settings.userName == null) {
        Message(s.loginRequired, s.loginRequiredHint, modifier)
        return
    }

    var progress by rememberSaveable { mutableStateOf(ListenProgress.LISTENING) }
    val scope = rememberCoroutineScope()
    val model = remember(progress, settings.userName) { BrowseModel(scope) { page, _, _ -> library.progressWorks(progress, page) } }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ListenProgress.entries.forEach { item ->
                FilterChip(selected = progress == item, onClick = { progress = item }, label = { Text(s.label(item)) })
            }
        }
        WorksGrid(model, onOpen)
    }
}
