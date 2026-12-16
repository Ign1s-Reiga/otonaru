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
                respond("""{"works":[],"pagination":{"currentPage":1,"pageSize":1,"totalCount":0}}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(AsmrJson) }
            },
        ))
    }

    private suspend fun loadEveryList() {
        library.works(1, Order.NEWEST, null)
        library.works(1, Order.NEWEST, "耳かき")
        library.progressWorks(ListenProgress.LISTENING, 1)
        library.playlistWorks(Playlist(id = "p", name = "n"), 1, null)
    }

    @Test
    fun largePagesAskEveryWorkListForTheSiteMaximum() = runTest {
        library.largePages = true
        loadEveryList()

        assertEquals<List<String?>>(listOf("96", "96", "96", "96"), pageSizes)
    }

    @Test
    fun defaultPagesKeepEachApisOwnSize() = runTest {
        loadEveryList()

        assertEquals(listOf(null, null, null, "24"), pageSizes)
    }
}
