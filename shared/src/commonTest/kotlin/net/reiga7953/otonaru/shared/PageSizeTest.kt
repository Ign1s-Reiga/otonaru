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

class PageSizeTest {
    private val pageSizes = mutableListOf<String?>()

    private val library = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString().let { dir ->
        Library(dir, dir, AsmrApi(
            client = HttpClient(MockEngine { req ->
                pageSizes += req.url.parameters["pageSize"]
                respond("""{"works":[],"playlists":[],"pagination":{"page":1,"pageSize":96,"totalCount":200}}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(AsmrJson) }
            },
        ))
    }

    @Test
    fun everyWorkListAsksForTheSiteMaximum() = runTest {
        library.works(1, Order.NEWEST, null)
        library.works(1, Order.NEWEST, "耳かき")
        library.progressWorks(ListenProgress.LISTENING, 1)
        library.playlistWorks(Playlist(id = "p", name = "n"), 1, null)

        assertEquals<List<String?>>(listOf("96", "96", "96", "96"), pageSizes)
    }

    /** 返事に currentPage が無くても、次に読むページは進む（1 ページ目とみなすと、2 ページ目を読み続ける） */
    @Test
    fun pagesAreCountedByWhatWasAskedFor() = runTest {
        val playlist = Playlist(id = "p", name = "n")
        val pages = listOf(2, 3).flatMap { page ->
            listOf(
                library.playlists(page).pagination,
                library.playlistWorks(playlist, page, null).pagination,
                library.playlistWorks(playlist, page, "耳かき").pagination,
                library.progressWorks(ListenProgress.LISTENING, page).pagination,
            )
        }

        assertEquals(List(4) { 2 to true } + List(4) { 3 to false }, pages.map { it.currentPage to it.hasNext })
    }
}
