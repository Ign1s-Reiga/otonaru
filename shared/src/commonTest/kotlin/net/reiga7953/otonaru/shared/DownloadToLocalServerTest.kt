package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 応答は Number178/kikoeru-express v0.6.21 の src/routes/{config,syncer}.ts に合わせてある。 */
class DownloadToLocalServerTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private var config = """{"config":{"rootFolders":[{"name":"remote","type":"openlist"},{"name":"VoiceWork","path":"/usr/src/app/VoiceWork"}],"auth":false}}"""
    private var configStatus = HttpStatusCode.OK
    private var sync = HttpStatusCode.OK to """{"success":true}"""
    private var task = HttpStatusCode.OK to """{"success":true,"info":[]}"""
    private var taskRequests = 0
    private var onTask = {}
    private var sent: String? = null
    private val serverTokens = mutableListOf<String?>()
    private val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
    private val work = Work(id = 1683351, title = "夜", sourceId = "RJ01683351")

    private val library = Library(dir, dir, AsmrApi(
        client = HttpClient(MockEngine { req ->
            if (req.url.host == "nas.local") serverTokens += req.headers[HttpHeaders.Authorization]
            when ("${req.url.host}${req.url.encodedPath}") {
                "nas.local/kikoeru/api/config/admin" -> respond(config, configStatus, json)
                "nas.local/kikoeru/api/syncer/task" -> {
                    taskRequests++
                    onTask()
                    respond(task.second, task.first, json)
                }
                "nas.local/kikoeru/api/syncer" -> {
                    sent = (req.body as TextContent).text
                    respond(sync.second, sync.first, json)
                }
                "api.asmr.one/api/auth/me" -> respond("""{"token":"t0ken"}""", HttpStatusCode.OK, json)
                "api.asmr.one/api/tracks/1683351" -> respond(
                    """[{"type":"folder","title":"..","children":[
                        {"type":"audio","title":"1/夜?.mp3","hash":"1/0","mediaStreamUrl":"https://a/s","mediaDownloadUrl":"http://a/d.mp3","duration":1.5},
                        {"type":"text","title":"1.vtt","mediaDownloadUrl":"https://a/d.vtt"},
                        {"type":"text","title":"x","mediaDownloadUrl":"file:///etc/passwd"}]}]""",
                    HttpStatusCode.OK, json,
                )
                else -> respond("{}", HttpStatusCode.NotFound, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    )).apply { setLocalServer("http://nas.local/kikoeru") }

    @Test
    fun asksTheServerToDownloadEveryFile() = runTest {
        library.login("tester", "secret")

        assertTrue(library.downloadToLocalServer(work))

        val files = """{"type":"audio","title":"1_夜_.mp3","mediaDownloadUrl":"https://a/d.mp3"},{"type":"text","title":"1.vtt","mediaDownloadUrl":"https://a/d.vtt"}"""
        assertEquals(
            """{"host":"${library.settings.value.server.url}","code":"RJ01683351","rootFolderName":"VoiceWork","overwrite":false,"treeTracks":[{"type":"folder","title":"_","children":[$files]}]}""",
            sent,
        )
        assertEquals(listOf<String?>(null, null), serverTokens) // asmr.one のトークンは渡さない
    }

    @Test
    fun offersTheServerOnlyWhenItsSyncApiAnswers() = runTest {
        for (answer in listOf(
            HttpStatusCode.NotFound to "Cannot GET /api/syncer/task", // 本家の Kikoeru
            HttpStatusCode.Unauthorized to "{}",
            HttpStatusCode.OK to "<html>",
            HttpStatusCode.OK to "{}",
        )) {
            task = answer
            library.checkDownloadServer()
            assertNull(library.downloadServer.value, answer.second)
        }

        task = HttpStatusCode.OK to """{"success":true,"info":[]}"""
        taskRequests = 0
        library.checkDownloadServer()
        library.checkDownloadServer()
        assertEquals("http://nas.local/kikoeru", library.downloadServer.value)
        assertEquals(1, taskRequests)
    }

    @Test
    fun ignoresTheAnswerOfAServerThatIsNoLongerSet() = runTest {
        onTask = { library.setLocalServer("http://pc.local") }
        library.checkDownloadServer()
        assertNull(library.downloadServer.value)
    }

    @Test
    fun saysNoWhenTheServerCannotDoIt() = runTest {
        sync = HttpStatusCode.NotFound to "Cannot POST /api/syncer" // 本家の Kikoeru
        assertFalse(library.downloadToLocalServer(work))

        sync = HttpStatusCode.OK to "{}" // 何にでも 200 を返すサーバー
        assertFalse(library.downloadToLocalServer(work))

        sent = null
        config = """{"config":{"rootFolders":[{"name":"remote","type":"openlist"}]}}"""
        assertFalse(library.downloadToLocalServer(work))
        configStatus = HttpStatusCode.Unauthorized
        assertFalse(library.downloadToLocalServer(work))
        assertNull(sent)
    }

    @Test
    fun treatsAnUnfinishedDownloadAsStartedAndReportsOtherErrors() = runTest {
        sync = HttpStatusCode.InternalServerError to """{"success":false,"error":"same code task is not finished yet: RJ01683351"}"""
        assertTrue(library.downloadToLocalServer(work))

        sync = HttpStatusCode.InternalServerError to """{"success":false,"error":"root folder path not exists: /x"}"""
        assertFailsWith<ServerResponseException> { library.downloadToLocalServer(work) }
    }

    @Test
    fun keepsNamesInAFolderApart() {
        fun file(title: String) = TrackNode("audio", title, mediaDownloadUrl = "https://a/$title")
        val tree = listOf(
            file("Q?.mp3"), file("Q:.mp3"), file("q_.MP3"), file("a.mp3"),
            TrackNode("folder", "本編?", children = listOf(file("a.mp3"))),
            TrackNode("folder", "本編:", children = listOf(file("a.mp3"))),
            TrackNode("folder", "#1 特典"),
        ).forServer()

        assertEquals(listOf("Q_.mp3", "_Q_.mp3", "__q_.MP3", "a.mp3", "本編_", "_本編_", "_1 特典"), tree.map { it.title })
        assertEquals(listOf("a.mp3", "a.mp3"), tree.flatMap { it.children }.map { it.title }) // 別のフォルダーなら同じ名前のまま
        assertEquals("https://a/Q:.mp3", tree[1].mediaDownloadUrl)
    }

    @Test
    fun sendsOnlyAWorkNumberAsTheFolderName() = runTest {
        assertFailsWith<IllegalArgumentException> { library.downloadToLocalServer(work.copy(sourceId = "../RJ01683351")) }
        assertNull(sent)
    }
}
