package net.reiga7953.otonaru.android

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import net.reiga7953.otonaru.ui.AudioPlayer
import net.reiga7953.otonaru.ui.PlayerState
import net.reiga7953.otonaru.ui.QueueItem
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** 配信 URL をファイル URI のクエリに載せる。ファイルが消えていたら PlaybackService がそちらを開く（MediaItem を越えて渡せるのは URI だけ）。 */
private fun Uri.withStreamFallback(fallback: String?): Uri =
    if (fallback == null) this else buildUpon().appendQueryParameter(STREAM_FALLBACK, fallback).build()

internal const val STREAM_FALLBACK = "stream_fallback"

/** MediaMetadata の extras に入れる作品 id。Activity を作り直しても、再生中の作品ページを開けるように。 */
private const val WORK_ID = "work_id"

/** PlaybackService の MediaSession に繋ぐ MediaController。Activity が消えても再生はサービス側で続く。 */
class AndroidPlayer(private val context: Context) : AudioPlayer {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val scope = MainScope()
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: Pair<List<QueueItem>, Int>? = null // 接続前に押された再生

    init {
        // 再生位置はイベントで来ないので再生中だけポーリング
        scope.launch {
            while (true) {
                delay(500)
                if (controller?.isPlaying == true) sync()
            }
        }
    }

    /** サービスに繋ぐ。画面を開くたびに呼ぶ（繋がっていれば何もしない）。 */
    fun connect() {
        if (future != null) return
        val f = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        future = f
        f.addListener({
            if (future !== f) return@addListener // 繋がる前に切られた
            controller = f.get().apply {
                addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = sync()
                })
            }
            pending?.let { (queue, index) -> play(queue, index) }
            pending = null
            sync()
        }, ContextCompat.getMainExecutor(context))
    }

    /** サービスから離れる。繋いだままだと stopSelf してもサービス（と通知）が残るので、止まったまま閉じられたら呼ぶ。 */
    fun disconnect() {
        future?.let(MediaController::releaseFuture)
        future = null
        controller = null
        _state.value = PlayerState()
    }

    private fun sync() {
        val c = controller ?: return
        // Activity 再生成後も復元できるよう、キュー情報は MediaItem 側から組み立てる
        val item = c.currentMediaItem?.let {
            QueueItem(
                id = it.mediaId,
                title = it.mediaMetadata.title?.toString().orEmpty(),
                artist = it.mediaMetadata.artist?.toString().orEmpty(),
                artworkUrl = it.mediaMetadata.artworkUri?.toString().orEmpty(),
                uri = it.localConfiguration?.uri?.toString().orEmpty(),
                workId = it.mediaMetadata.extras?.takeIf { e -> e.containsKey(WORK_ID) }?.getInt(WORK_ID),
            )
        }
        _state.value = PlayerState(item, c.isPlaying, c.currentPosition, c.duration.coerceAtLeast(0))
    }

    override fun play(queue: List<QueueItem>, index: Int) {
        val c = controller ?: run { pending = queue to index; connect(); return }
        c.setMediaItems(queue.map { it.toMediaItem() }, index, 0)
        c.prepare()
        c.play()
    }

    override fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    override fun next() {
        controller?.seekToNextMediaItem()
    }

    override fun previous() {
        controller?.seekToPrevious()
    }

    override fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    private fun QueueItem.toMediaItem() = MediaItem.Builder()
        .setMediaId(id)
        .setUri(if (uri.startsWith("/")) Uri.fromFile(File(uri)).withStreamFallback(fallbackUri) else Uri.parse(uri))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setArtworkUri(Uri.parse(artworkUrl))
                .setExtras(workId?.let { Bundle().apply { putInt(WORK_ID, it) } })
                .build()
        )
        .build()
}
