package net.reiga7953.otonaru.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Order
import net.reiga7953.otonaru.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

fun main() {
    val library = Library("C:/Users/Re1ga/AppData/Local/Temp/claude/s/536008420370/scratchpad/snap-work")
    val work = runBlocking { library.works(1, Order.NEWEST, "\$age:general\$").works.first { it.vas.isNotEmpty() } }
    val player = object : AudioPlayer {
        override val state = MutableStateFlow(PlayerState())
        override fun play(queue: List<QueueItem>, index: Int) {}
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seekTo(positionMs: Long) {}
    }
    for ((name, w) in listOf("narrow" to 420, "wide" to 1100)) {
        val scene = ImageComposeScene(w, 900, Density(1f)) {
            OtonaruTheme(dark = false) { Surface(color = MaterialTheme.colorScheme.surface) {
                WorkScreen(work, library, player, PlayerState(), onSearch = { t, k -> println("search $t -> $k") })
            } }
        }
        var t = 0L
        repeat(60) { scene.render(t); t += 100_000_000; Thread.sleep(100) }
        File("C:/Users/Re1ga/AppData/Local/Temp/claude/s/536008420370/scratchpad/work-$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
    System.exit(0)
}
