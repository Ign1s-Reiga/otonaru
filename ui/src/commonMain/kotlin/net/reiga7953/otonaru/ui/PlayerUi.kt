package net.reiga7953.otonaru.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Replay5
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
                IconButton(onClick = player::next) { Icon(Icons.Filled.SkipNext, contentDescription = LocalStrings.current.next) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    state: PlayerState,
    player: AudioPlayer,
    sleepTimer: SleepTimer,
    rewindSeconds: Int,
    forwardSeconds: Int,
    onDismiss: () -> Unit,
    /** 再生中の作品のページを開く。どの作品か分からない曲（null）ではボタンを出さない。 */
    onOpenWork: (() -> Unit)?,
) {
    val item = state.item ?: return
    val s = LocalStrings.current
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
            // 5 つで 296dp。幅 360dp の端末でもシートの余白（左右 24dp）の内側に収まる大きさにする
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { player.seekTo((state.positionMs - rewindSeconds * 1000L).coerceAtLeast(0)) }) {
                    Icon(rewindIcon(rewindSeconds), contentDescription = s.rewindBy(rewindSeconds))
                }
                FilledTonalIconButton(onClick = player::previous, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = s.previous)
                }
                FilledIconButton(onClick = player::toggle, modifier = Modifier.size(72.dp)) {
                    PlayPauseIcon(state.playing, Modifier.size(36.dp))
                }
                FilledTonalIconButton(onClick = player::next, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = s.next)
                }
                IconButton(onClick = {
                    val target = state.positionMs + forwardSeconds * 1000L
                    player.seekTo(if (state.durationMs > 0) target.coerceAtMost(state.durationMs) else target)
                }) {
                    Icon(forwardIcon(forwardSeconds), contentDescription = s.forwardBy(forwardSeconds))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenWork != null) {
                    TextButton(onClick = onOpenWork) {
                        Icon(Icons.Filled.Album, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.openWork)
                    }
                }
                SleepTimerButton(sleepTimer)
            }
        }
    }
}

/** スリープタイマー。動いている間はボタンに残り時間を出す。 */
@Composable
private fun SleepTimerButton(timer: SleepTimer) {
    val s = LocalStrings.current
    val sleep by timer.state.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Filled.Bedtime, contentDescription = if (sleep == null) null else s.sleepTimer)
            Spacer(Modifier.width(8.dp))
            Text(
                when (val value = sleep) {
                    null -> s.sleepTimer
                    SleepState.EndOfTrack -> s.sleepEndOfTrack
                    is SleepState.Remaining -> formatTime(value.time.inWholeMilliseconds)
                },
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (sleep != null) DropdownMenuItem(text = { Text(s.sleepOff) }, onClick = { open = false; timer.cancel() })
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                DropdownMenuItem(text = { Text(s.sleepMinutes(minutes)) }, onClick = { open = false; timer.start(minutes) })
            }
            DropdownMenuItem(text = { Text(s.sleepEndOfTrack) }, onClick = { open = false; timer.startEndOfTrack() })
        }
    }
}

@Composable
private fun PlayPauseIcon(playing: Boolean, modifier: Modifier = Modifier) = Icon(
    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
    contentDescription = LocalStrings.current.let { if (playing) it.pause else it.play },
    modifier = modifier,
)

// Material Icons に秒数入りがあるのは 5 / 10 / 30 秒だけ
private fun rewindIcon(seconds: Int) = when (seconds) {
    5 -> Icons.Filled.Replay5
    10 -> Icons.Filled.Replay10
    30 -> Icons.Filled.Replay30
    else -> Icons.Filled.Replay
}

private fun forwardIcon(seconds: Int) = when (seconds) {
    5 -> Icons.Filled.Forward5
    10 -> Icons.Filled.Forward10
    30 -> Icons.Filled.Forward30
    else -> Icons.Filled.FastForward
}
