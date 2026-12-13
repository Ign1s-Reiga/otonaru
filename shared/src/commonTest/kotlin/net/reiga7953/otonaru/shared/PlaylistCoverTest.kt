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
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistCoverTest {
    private var requests = 0

    private val library = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString().let { dir ->
        Library(dir, dir, AsmrApi(
            client = HttpClient(MockEngine { request ->
                if (request.url.encodedPath.endsWith("get-playlists")) {
                    return@MockEngine respond("""{"playlists":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                requests++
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
    fun reloadingTheFirstPageForgetsCovers() = runTest {
        val playlist = Playlist(id = "p", name = "n", worksCount = 3)
        library.playlistCover(playlist)

        // 作品数が同じでも先頭の作品は入れ替わりうるので、一覧を読み直したら取り直す
        library.playlists(2)
        assertEquals("https://example.com/1.jpg", library.cachedPlaylistCover(playlist))
        library.playlists(1)
        assertNull(library.cachedPlaylistCover(playlist))
        assertEquals("https://example.com/2.jpg", library.playlistCover(playlist))
    }
}
