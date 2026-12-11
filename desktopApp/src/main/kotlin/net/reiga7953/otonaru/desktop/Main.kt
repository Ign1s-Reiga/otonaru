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
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.ui.OtonaruApp
import net.reiga7953.otonaru.ui.OtonaruTheme
import org.jetbrains.skia.Image
import java.io.File

fun main() {
    val library = Library(File(System.getProperty("user.home"), "Music/otonaru").absolutePath)
    val player = runCatching { VlcPlayer() }
    val icon = BitmapPainter(Image.makeFromEncoded(ClassLoader.getSystemResourceAsStream("icon.png")!!.readBytes()).toComposeImageBitmap())

    application {
        Window(
            onCloseRequest = { player.getOrNull()?.close(); exitApplication() },
            title = "otonaru",
            icon = icon,
            state = rememberWindowState(width = 1100.dp, height = 780.dp),
        ) {
            player.fold(
                onSuccess = { OtonaruApp(library, it) },
                onFailure = {
                    OtonaruTheme {
                        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text("再生には VLC 3.x (64bit) が必要です。https://www.videolan.org からインストールしてください。\n\n${it.message}")
                        }
                    }
                },
            )
        }
    }
}
