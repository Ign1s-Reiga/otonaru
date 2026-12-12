package net.reiga7953.otonaru.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.MainScope
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.settingsDir
import net.reiga7953.otonaru.ui.OtonaruApp
import net.reiga7953.otonaru.ui.OtonaruTheme
import net.reiga7953.otonaru.ui.SleepTimer
import net.reiga7953.otonaru.ui.stringsFor
import org.jetbrains.skia.Image
import java.io.File

fun main() {
    val home = System.getProperty("user.home")
    // 設定（ログイントークンを含む）は「ミュージック」ではなく各 OS のアプリ用設定フォルダーに置く
    val mac = System.getProperty("os.name").startsWith("Mac")
    val preferred = when {
        System.getenv("APPDATA") != null -> File(System.getenv("APPDATA"), "otonaru")
        mac -> File(home, "Library/Application Support/otonaru")
        else -> File(home, ".config/otonaru")
    }.absolutePath
    // 1.2.0 までの macOS は ~/.config に置いていたので移す（移せなければ元の場所を使い続ける）
    val configDir = if (mac) settingsDir(File(home, ".config/otonaru").absolutePath, preferred) else preferred
    val library = Library(File(home, "Music/otonaru").absolutePath, configDir)
    val player = runCatching { VlcPlayer() }
    val sleepTimer = player.map { SleepTimer(it, MainScope()) }
    val icon = BitmapPainter(Image.makeFromEncoded(ClassLoader.getSystemResourceAsStream("icon.png")!!.readBytes()).toComposeImageBitmap())

    application {
        Window(
            onCloseRequest = { player.getOrNull()?.close(); exitApplication() },
            title = "otonaru",
            icon = icon,
            state = rememberWindowState(width = 1100.dp, height = 780.dp),
        ) {
            player.fold(
                onSuccess = { OtonaruApp(library, it, sleepTimer.getOrThrow()) },
                onFailure = {
                    OtonaruTheme {
                        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text("${stringsFor(library.settings.value.language).vlcMissing}\n\n${it.message}")
                        }
                    }
                },
            )
        }
    }
}
