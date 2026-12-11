package net.reiga7953.otonaru.ui

import androidx.compose.foundation.background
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

@Composable
fun DownloadsScreen(library: Library, onOpen: (Work) -> Unit, modifier: Modifier = Modifier) {
    val progress by library.progress.collectAsState()
    // キューの増減（開始・完了）のときだけディスクを読み直す
    val works = remember(progress.keys) { library.downloadedWorks() }

    if (works.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(LocalStrings.current.noDownloads, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(works, key = { it.id }) { work ->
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
                modifier = Modifier.clickable { onOpen(work) },
            )
        }
    }
}
