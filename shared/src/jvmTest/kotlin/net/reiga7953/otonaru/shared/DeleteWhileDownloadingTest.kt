package net.reiga7953.otonaru.shared

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import java.net.ServerSocket
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DeleteWhileDownloadingTest {
    @Test
    fun deletingAWorkStopsItsRunningAndQueuedDownloads() = runBlocking {
        // 接続は受けるが応答しないサーバー。ダウンロードは止めない限り終わらない
        ServerSocket(0).use { server ->
            val root = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}")
            val library = Library(root.toString())
            val work = Work(id = 1, title = "w")
            val dir = Path(root, "1")
            SystemFileSystem.createDirectories(dir)
            SystemFileSystem.sink(Path(dir, "tracks.json")).close() // tracks.json の取得（本物の API）をさせない
            // 同時に落とすのは 2 曲までなので、3 曲目は順番待ちになる
            val tracks = (1..3).map { Track("1/$it", "$it.wav", "", "", "http://127.0.0.1:${server.localPort}/$it", 0.0, 0) }

            library.download(work, tracks)
            withTimeout(10_000) { library.deleteWork(work) }
            delay(500) // 止め損ねた曲がフォルダーを作り直さないか

            assertFalse(SystemFileSystem.exists(dir))
            assertEquals(emptyMap(), library.progress.value)
        }
    }
}
