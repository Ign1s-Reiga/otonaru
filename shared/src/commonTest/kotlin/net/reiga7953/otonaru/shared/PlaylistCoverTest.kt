package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistCoverTest {
    private var requests = 0
    private var started: CompletableDeferred<Unit>? = null
    private var gate: CompletableDeferred<Unit>? = null

    private val library = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString().let { dir ->
        Library(dir, dir, AsmrApi(
            client = HttpClient(MockEngine {
                requests++
                started?.complete(Unit)
                gate?.await()
                respond(
                    """{"works":[{"id":1,"title":"t","mainCoverUrl":"https://example.com/$requests.jpg"}],"pagination":{"currentPage":1,"pageSize":1,"totalCount":3}}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(AsmrJson) }
            },
        ))
    }

    @Test
    fun coverIsFetchedOncePerWorksCount() = runTest {
        val playlist = Playlist(id = "p", name = "n", worksCount = 3)
        assertNull(library.cachedPlaylistCover(playlist))

        assertEquals("https://example.com/1.jpg", library.playlistCover(playlist))
        assertEquals("https://example.com/1.jpg", library.playlistCover(playlist))
        assertEquals("https://example.com/1.jpg", library.cachedPlaylistCover(playlist))
        assertEquals(1, requests)

        // 作品を足したら一番新しい作品が変わるので取り直す
        assertEquals("https://example.com/2.jpg", library.playlistCover(playlist.copy(worksCount = 4)))
        assertEquals(2, requests)
    }

    @Test
    fun coverInTheListIsUsedWithoutARequest() = runTest {
        val playlist = AsmrJson.decodeFromString<Playlist>("""{"id":"p","name":"n","works_count":3,"mainCoverUrl":"https://example.com/list.jpg"}""")

        assertEquals("https://example.com/list.jpg", library.cachedPlaylistCover(playlist))
        assertEquals("https://example.com/list.jpg", library.playlistCover(playlist))
        assertNull(library.playlistCover(playlist.copy(worksCount = 0))) // 空のプレイリストはアイコン
        assertEquals(0, requests)

        // 画像の URL として使えないものは無視して、中身の先頭から取る
        assertEquals("https://example.com/1.jpg", library.playlistCover(playlist.copy(mainCoverUrl = "/static/cover.jpg")))
        assertEquals(1, requests)
    }

    @Test
    fun forgettingCoversFetchesThemAgain() = runTest {
        val playlist = Playlist(id = "p", name = "n", worksCount = 3)
        library.playlistCover(playlist)

        // 作品数が同じでも先頭の作品は入れ替わりうるので、引っ張って更新したら取り直す
        library.forgetPlaylistCovers()
        assertNull(library.cachedPlaylistCover(playlist))
        assertEquals("https://example.com/2.jpg", library.playlistCover(playlist))
        assertEquals("https://example.com/2.jpg", library.cachedPlaylistCover(playlist))
    }

    @Test
    fun fetchStartedBeforeForgettingIsNotRemembered() = runTest {
        val playlist = Playlist(id = "p", name = "n", worksCount = 3)
        started = CompletableDeferred()
        gate = CompletableDeferred()
        val fetch = async { library.playlistCover(playlist) }
        started!!.await()

        library.forgetPlaylistCovers()
        gate!!.complete(Unit)
        assertEquals("https://example.com/1.jpg", fetch.await())
        assertNull(library.cachedPlaylistCover(playlist))
    }
}
