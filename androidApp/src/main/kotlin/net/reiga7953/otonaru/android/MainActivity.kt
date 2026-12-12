package net.reiga7953.otonaru.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import net.reiga7953.otonaru.shared.ThemeMode
import net.reiga7953.otonaru.ui.OtonaruApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as OtonaruApplication
        val library = app.library
        app.player.connect() // 閉じたときに切っていたら繋ぎ直す
        setContent { OtonaruApp(library, app.player, app.sleepTimer) }
        // アプリ内でテーマを固定したときもステータスバーの文字色を合わせる。
        // ナビゲーションバーは既定のままにする（透明にすると Android 8.0 の 3 ボタンが背景に埋もれる）
        lifecycleScope.launch {
            library.settings.collect {
                val style = when (it.theme) {
                    ThemeMode.SYSTEM -> SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
                    ThemeMode.LIGHT -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    ThemeMode.DARK -> SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style)
            }
        }
    }
}
