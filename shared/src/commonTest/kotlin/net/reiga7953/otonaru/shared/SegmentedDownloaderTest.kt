package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlinx.io.write
import kotlinx.io.writeString
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SegmentedDownloaderTest {
    private val data = Random(42).nextBytes(3_500_000)
    private val ranges = mutableListOf<String?>()
    private val lock = Mutex() // 分割した要求は別々のスレッドで同時に来る

    private fun server(supportsRange: Boolean = true) = HttpClient(MockEngine { req ->
        val range = req.headers[HttpHeaders.Range]
        lock.withLock { ranges += range }
        if (range == null || !supportsRange) return@MockEngine respond(data, HttpStatusCode.OK)
        val (start, end) = range.removePrefix("bytes=").split('-').map { it.toInt() }
        respond(
            data.copyOfRange(start, end + 1),
            HttpStatusCode.PartialContent,
            headersOf(HttpHeaders.ContentRange, "bytes $start-$end/${data.size}"),
        )
    })

    private fun tempDest(): Path {
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}")
        SystemFileSystem.createDirectories(dir)
        return Path(dir, "track.wav")
    }

    private fun read(path: Path) = SystemFileSystem.source(path).buffered().use { it.readByteArray() }

    @Test
    fun downloadsInParallelSegmentsAndCleansUp() = runTest {
        val dest = tempDest()
        var last = 0L
        SegmentedDownloader(server(), connections = 4).download("https://x/a", dest) { done, _ -> last = done }

        assertContentEquals(data, read(dest))
        assertEquals(data.size.toLong(), last)
        assertEquals(1 + 3, ranges.size) // probe + 3 分割（1MiB 単位、上限 4）
        assertTrue((0..3).none { SystemFileSystem.exists(Path("$dest.part$it")) })
    }

    @Test
    fun resumesFromExistingPartFile() = runTest {
        val dest = tempDest()
        SystemFileSystem.sink(Path("$dest.part0")).buffered().use { it.write(data, 0, 1000) }
        SystemFileSystem.sink(Path("$dest.meta")).buffered().use { it.writeString("${data.size}") }

        SegmentedDownloader(server(), connections = 1).download("https://x/a", dest)

        assertContentEquals(data, read(dest))
        assertEquals("bytes=1000-${data.size - 1}", ranges.last())
        assertFalse(SystemFileSystem.exists(Path("$dest.meta")))
    }

    @Test
    fun discardsPartsLeftFromADifferentRemoteFile() = runTest {
        val dest = tempDest()
        SystemFileSystem.sink(Path("$dest.part0")).buffered().use { it.write(ByteArray(5_000_000)) } // 旧ファイルの残骸（今より大きい）
        SystemFileSystem.sink(Path("$dest.meta")).buffered().use { it.writeString("5000000") }

        SegmentedDownloader(server(), connections = 1).download("https://x/a", dest)

        assertContentEquals(data, read(dest))
        assertEquals("bytes=0-${data.size - 1}", ranges.last())
    }

    @Test
    fun fallsBackToSingleRequestWithoutRangeSupport() = runTest {
        val dest = tempDest()
        SegmentedDownloader(server(supportsRange = false)).download("https://x/a", dest)

        assertContentEquals(data, read(dest))
        assertFalse(SystemFileSystem.exists(Path("$dest.part0")))
    }

    @Test
    fun failsInsteadOfSavingAnErrorPage() = runTest {
        val dest = tempDest()
        val client = HttpClient(MockEngine { respond("Not Found", HttpStatusCode.NotFound) })

        assertFailsWith<IllegalStateException> { SegmentedDownloader(client, retries = 1).download("https://x/a", dest) }
        assertFalse(SystemFileSystem.exists(dest))
    }

    @Test
    fun keepsPartsWhenTheServerFailsTemporarily() = runTest {
        val dest = tempDest()
        SystemFileSystem.sink(Path("$dest.part0")).buffered().use { it.write(data, 0, 1000) }
        SystemFileSystem.sink(Path("$dest.meta")).buffered().use { it.writeString("${data.size}") }
        val client = HttpClient(MockEngine { respond("Service Unavailable", HttpStatusCode.ServiceUnavailable) })

        assertFailsWith<IllegalStateException> { SegmentedDownloader(client, connections = 1).download("https://x/a", dest) }
        assertEquals(1000L, SystemFileSystem.metadataOrNull(Path("$dest.part0"))?.size) // 次回はここから再開できる

        SegmentedDownloader(server(), connections = 1).download("https://x/a", dest)
        assertContentEquals(data, read(dest))
        assertEquals("bytes=1000-${data.size - 1}", ranges.last())
    }
}
