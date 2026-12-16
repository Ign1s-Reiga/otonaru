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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalServerTest {
    private val requests = mutableListOf<String>()
    private var online = true
    private var works = """{"works":[{"id":7,"title":"夜","release":null,"vas":[{"id":3,"name":"耳野"}],"tags":[{"name":"耳かき"}]}],"pagination":{"currentPage":1,"pageSize":12,"totalCount":13}}"""
    private val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()

    private val library = Library(dir, dir, AsmrApi(
        client = HttpClient(MockEngine { req ->
            requests += "${req.url} ${req.headers[HttpHeaders.Authorization] ?: "-"}"
            if (!online) throw IOException("offline")
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            when (req.url.encodedPath) {
                "/api/auth/me" -> respond("""{"token":"t0ken"}""", HttpStatusCode.OK, json)
                "/api/works" -> respond(works, HttpStatusCode.OK, json)
                // Kikoeru の形。URL は / から始まるパスだけで、ファイル名を符号化しないこともある
                "/api/tracks/7" -> respond(
                    """[{"type":"folder","title":"本編","children":[
                        {"type":"audio","hash":"7/0","title":"1.mp3","mediaStreamUrl":"/api/media/stream/7/0","mediaDownloadUrl":"/media/download/夜 1.mp3"},
                        {"type":"audio","hash":"7/1","title":"2.mp3"}]}]""",
                    HttpStatusCode.OK, json,
                )
                "/api/work/7" -> respond("""{"id":7,"title":"夜"}""", HttpStatusCode.OK, json)
                else -> respond("""{"error":"not found"}""", HttpStatusCode.NotFound, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    ))

    @Test
    fun readsWorksAndTracksWithoutSendingTheSiteToken() = runTest {
        library.login("tester", "secret")
        assertTrue(library.setLocalServer(" 192.168.1.10:8888/ "))
        requests.clear()

        val page = library.localWorks(1)
        val work = page.works.single()
        val tracks = library.tracks(work)

        assertEquals("local-7", work.key)
        assertEquals("http://192.168.1.10:8888/api/cover/7", work.mainCoverUrl)
        assertEquals("http://192.168.1.10:8888/api/cover/7", work.thumbnailCoverUrl)
        assertTrue(page.pagination.hasNext)
        assertEquals(listOf("local-7/0", "local-7/1"), tracks.map { it.id })
        assertEquals("http://192.168.1.10:8888/api/media/stream/7/0", tracks[0].streamUrl)
        assertEquals("http://192.168.1.10:8888/media/download/%E5%A4%9C%201.mp3", tracks[0].downloadUrl)
        assertEquals("http://192.168.1.10:8888/api/media/stream/7/1", tracks[1].downloadUrl) // hash しか無い
        assertEquals(
            listOf(
                "http://192.168.1.10:8888/api/works?page=1&subtitle=0 -",
                "http://192.168.1.10:8888/api/tracks/7 -",
            ),
            requests,
        )
    }

    @Test
    fun opensAWorkByItsNumberWhenWorkInfoIsMissing() = runTest {
        library.setLocalServer("http://pc.local")

        assertEquals("local-7", library.work("local-7").key)
        assertEquals(listOf("http://pc.local/api/workInfo/7 -", "http://pc.local/api/work/7 -"), requests)
    }

    @Test
    fun stopsPagingWhenTheServerDoesNotPage() = runTest {
        library.setLocalServer("http://pc.local")

        works = """{"works":[{"id":7,"title":"夜"}]}"""
        assertFalse(library.localWorks(1).pagination.hasNext)
        works = """{"works":[{"id":7,"title":"夜"}],"pagination":{"totalCount":50}}"""
        assertFalse(library.localWorks(1).pagination.hasNext)
        // 何ページ目を頼んでも 1 ページ目を返すサーバー
        works = """{"works":[{"id":7,"title":"夜"}],"pagination":{"currentPage":1,"pageSize":12,"totalCount":50}}"""
        assertFalse(library.localWorks(2).pagination.hasNext)
    }

    @Test
    fun savedWorksStayApartFromTheSiteAndOpenOffline() = runTest {
        library.setLocalServer("http://pc.local")
        // 同じ番号の asmr.one の作品と、ローカルサーバーの作品をダウンロードしてある
        for ((folder, json) in listOf("7" to """{"id":7,"title":"site"}""", "local-7" to """{"id":7,"title":"local","otonaru_local":true}""")) {
            SystemFileSystem.createDirectories(Path(dir, folder))
            SystemFileSystem.sink(Path(dir, folder, "work.json")).buffered().use { it.writeString(json) }
        }
        val saved = library.downloadedWorks().associateBy { it.key }
        assertEquals("local", saved.getValue("local-7").title)
        assertEquals("site", saved.getValue("7").title)

        library.tracks(saved.getValue("local-7")) // 保存済みの作品なので、トラック一覧も残る
        online = false
        assertEquals("http://pc.local/api/media/stream/7/0", library.tracks(saved.getValue("local-7"))[0].streamUrl)
        assertEquals("local", library.work("local-7").title)
        assertFailsWith<IOException> { library.tracks(saved.getValue("7")) }
    }

    @Test
    fun asksNothingUntilAServerIsSet() = runTest {
        assertFailsWith<IllegalStateException> { library.localWorks(1) }
        assertEquals(emptyList(), requests)
    }

    @Test
    fun opensOnlyHttpUrlsFromTheServer() {
        val base = "http://pc.local/kikoeru"
        assertEquals("http://pc.local/media/1.mp3", resolveUrl(base, "/media/1.mp3"))
        assertEquals("http://pc.local/kikoeru/1.mp3?from=a://b", resolveUrl(base, "1.mp3?from=a://b"))
        assertEquals("HTTPS://cdn.example/1.mp3", resolveUrl(base, "HTTPS://cdn.example/1.mp3"))
        assertEquals("http://pc.local//evil/share", resolveUrl(base, "//evil/share"))
        assertNull(resolveUrl(base, "file:///C:/secret.txt"))
        assertNull(resolveUrl(base, "smb://evil/share/1.mp3"))

        val tracks = """[{"type":"audio","title":"a","hash":"1/0","mediaStreamUrl":"smb://evil/a"},
            {"type":"audio","title":"b","hash":"1/1","mediaStreamUrl":"/b","mediaDownloadUrl":"file:///b"}]"""
        val track = parseTracks(tracks, base).single()
        assertEquals("http://pc.local/b", track.streamUrl)
        assertEquals("http://pc.local/b", track.downloadUrl)
    }

    @Test
    fun siteAudioIsAlwaysFetchedOverHttps() {
        val json = """[{"type":"audio","title":"a","hash":"1/0","mediaStreamUrl":"http://cdn.example/a","mediaDownloadUrl":"file:///a","streamLowQualityUrl":"smb://evil/a"},
            {"type":"audio","title":"b","hash":"1/1","mediaStreamUrl":"smb://evil/b"}]"""
        val track = parseTracks(json).single()
        assertEquals("https://cdn.example/a", track.streamUrl)
        assertEquals("https://cdn.example/a", track.downloadUrl)
        assertNull(track.lowQualityUrl)
    }

    @Test
    fun normalizesTheServerUrl() {
        assertEquals("", normalizeServerUrl("  "))
        assertEquals("http://192.168.1.10:8888", normalizeServerUrl("192.168.1.10:8888"))
        assertEquals("https://pc.local/kikoeru", normalizeServerUrl("https://pc.local/kikoeru/"))
        assertNull(normalizeServerUrl("ftp://pc.local"))
        assertNull(normalizeServerUrl("http://"))
        assertNull(normalizeServerUrl("my server"))
        assertNull(normalizeServerUrl("http://pc.local:port"))
    }
}
