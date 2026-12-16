package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OpenWorkTest {
    private var online = true
    private val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()

    private val library = Library(dir, dir, AsmrApi(
        client = HttpClient(MockEngine {
            if (!online) throw IOException("offline")
            respond("""{"id":7,"title":"online"}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    ))

    @Test
    fun opensFromTheSiteWhenOnline() = runTest {
        assertEquals("online", library.work("7").title)
    }

    @Test
    fun opensADownloadedWorkOffline() = runTest {
        online = false
        assertFailsWith<IOException> { library.work("7") }

        // ダウンロードしたときに保存した作品情報（<root>/<id>/work.json）
        SystemFileSystem.createDirectories(Path(dir, "7"))
        SystemFileSystem.sink(Path(dir, "7", "work.json")).buffered().use { it.writeString("""{"id":7,"title":"saved"}""") }
        assertEquals("saved", library.work("7").title)
    }
}
