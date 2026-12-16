package net.reiga7953.otonaru.ui

import kotlinx.coroutines.flow.StateFlow

/**
 * uri は http(s) URL かローカルファイルの絶対パス。
 * fallbackUri は uri がローカルファイルのときだけ付ける配信 URL で、再生までにそのファイルが消されていたらこちらを流す。
 * workKey（Work.key）はプレイヤー画面から作品ページを開くのに使う。
 */
data class QueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val uri: String,
    val fallbackUri: String? = null,
    val workKey: String? = null,
)

data class PlayerState(
    val item: QueueItem? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/** プラットフォームごとの再生エンジン（Android: Media3 / Desktop: vlcj）。 */
interface AudioPlayer {
    val state: StateFlow<PlayerState>
    fun play(queue: List<QueueItem>, index: Int)
    fun toggle()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val mmss = "${(s % 3600 / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    return if (h > 0) "$h:$mmss" else mmss
}
