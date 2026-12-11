package net.reiga7953.otonaru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

private fun PlayerState.fraction() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

@Composable
fun MiniPlayer(state: PlayerState, player: AudioPlayer, onOpen: () -> Unit) {
    val item = state.item ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, onClick = onOpen) {
        Column {
            LinearProgressIndicator(progress = { state.fraction() }, modifier = Modifier.fillMaxWidth().height(2.dp))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = item.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = player::toggle) { PlayPauseIcon(state.playing) }
                IconButton(onClick = player::next) { Icon(Icons.Filled.SkipNext, contentDescription = "次へ") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(state: PlayerState, player: AudioPlayer, onDismiss: () -> Unit) {
    val item = state.item ?: return
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AsyncImage(
                model = item.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(4f / 3f)
                    .clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Text(item.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val range = 0f..state.durationMs.coerceAtLeast(1).toFloat()
            var scrub by remember { mutableStateOf<Float?>(null) }
            Column(Modifier.widthIn(max = 480.dp)) {
                Slider(
                    value = (scrub ?: state.positionMs.toFloat()).coerceIn(range),
                    onValueChange = { scrub = it },
                    onValueChangeFinished = { scrub?.let { player.seekTo(it.toLong()) }; scrub = null },
                    valueRange = range,
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(formatTime(scrub?.toLong() ?: state.positionMs), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(state.durationMs), style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = player::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "前へ")
                }
                FilledIconButton(onClick = player::toggle, modifier = Modifier.size(80.dp)) {
                    PlayPauseIcon(state.playing, Modifier.size(40.dp))
                }
                FilledTonalIconButton(onClick = player::next, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "次へ")
                }
            }
        }
    }
}

@Composable
private fun PlayPauseIcon(playing: Boolean, modifier: Modifier = Modifier) = Icon(
    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
    contentDescription = if (playing) "一時停止" else "再生",
    modifier = modifier,
)
