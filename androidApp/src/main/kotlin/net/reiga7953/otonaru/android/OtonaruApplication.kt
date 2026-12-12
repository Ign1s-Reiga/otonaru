package net.reiga7953.otonaru.android

import android.app.Application
import android.os.Environment
import kotlinx.coroutines.MainScope
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.ui.SleepTimer

class OtonaruApplication : Application() {
    // Activity が作り直されてもダウンロードキューが生き続けるようプロセス単位で持つ
    val library: Library by lazy {
        // 音声は容量の大きい外部の専用領域、設定（ログイン情報を含む）は他アプリから読めない内部領域に置く
        Library((getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir).absolutePath, filesDir.absolutePath)
            .apply { largePages = true } // 一覧は下まで来たら足していくので、1 回で多めに取る
    }

    // 画面を閉じても再生はサービスで続くので、スリープタイマーもプロセス単位で持ち、そのためにプレーヤー（コントローラー）もここに置く
    val player: AndroidPlayer by lazy { AndroidPlayer(this) }
    val sleepTimer: SleepTimer by lazy { SleepTimer(player, MainScope()) }
}
