package net.reiga7953.otonaru.desktop

import net.reiga7953.otonaru.ui.AudioPlayer
import net.reiga7953.otonaru.ui.PlayerState
import net.reiga7953.otonaru.ui.QueueItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File

/** VLC (libvlc) で再生する。WAV / FLAC / MP3 / M4A をまとめて扱えるため採用。 */
class VlcPlayer : AudioPlayer, AutoCloseable {
    private val factory = MediaPlayerFactory("--no-video")
    private val mp = factory.mediaPlayers().newMediaPlayer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var queue: List<QueueItem> = emptyList()
    @Volatile private var index = 0

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    init {
        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            // libvlc のコールバックスレッドから libvlc を呼ぶとデッドロックするので submit で逃がす
            override fun finished(mediaPlayer: MediaPlayer) = mediaPlayer.submit { next() }
            override fun playing(mediaPlayer: MediaPlayer) = mediaPlayer.submit { sync() }
            override fun paused(mediaPlayer: MediaPlayer) = mediaPlayer.submit { sync() }
            override fun stopped(mediaPlayer: MediaPlayer) = mediaPlayer.submit { sync() }
        })
        scope.launch {
            while (true) {
                delay(500)
                sync()
            }
        }
    }

    private fun sync() {
        val status = mp.status()
        _state.value = PlayerState(queue.getOrNull(index), status.isPlaying, status.time().coerceAtLeast(0), status.length().coerceAtLeast(0))
    }

    override fun play(queue: List<QueueItem>, index: Int) {
        this.queue = queue
        this.index = index
        val item = queue[index]
        mp.media().play(item.fallbackUri?.takeIf { !File(item.uri).exists() } ?: item.uri)
        sync()
    }

    override fun toggle() {
        if (mp.status().isPlaying) mp.controls().pause() else mp.controls().play()
    }

    override fun next() {
        if (index + 1 < queue.size) play(queue, index + 1)
    }

    override fun previous() {
        if (mp.status().time() > 3_000 || index == 0) seekTo(0) else play(queue, index - 1)
    }

    override fun seekTo(positionMs: Long) {
        mp.controls().setTime(positionMs)
        sync()
    }

    override fun close() {
        scope.cancel()
        mp.release()
        factory.release()
    }
}
