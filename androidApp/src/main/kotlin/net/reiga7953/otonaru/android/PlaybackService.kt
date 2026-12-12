package net.reiga7953.otonaru.android

import android.content.Intent
import android.net.Uri
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // イヤホンが抜けたら止める
            .setWakeMode(C.WAKE_MODE_NETWORK) // 画面オフ中のストリーミングを維持
            .setMediaSourceFactory(DefaultMediaSourceFactory(ResolvingDataSource.Factory(DefaultDataSource.Factory(this), ::resolve)))
            .build()
        session = MediaSession.Builder(this, player).build()
    }

    // ダウンロード済みの曲が消されていたら配信で流す。開くたびに見るので、再生中の曲を消して巻き戻したときも続く
    private fun resolve(spec: DataSpec): DataSpec {
        val uri = spec.uri
        if (uri.scheme != "file") return spec
        val fallback = uri.getQueryParameter(STREAM_FALLBACK) ?: return spec
        val file = uri.buildUpon().clearQuery().build()
        return spec.withUri(if (File(file.path.orEmpty()).exists()) file else Uri.parse(fallback))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            // アプリ（Application）が持つコントローラーが繋がったままだと、stopSelf してもサービスと通知が残る
            (application as OtonaruApplication).player.disconnect()
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
