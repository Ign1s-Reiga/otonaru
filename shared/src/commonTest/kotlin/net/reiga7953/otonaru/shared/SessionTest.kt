package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

class SessionTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    /** GET /api/auth/me の答え。null は通信できない。 */
    private var me: HttpStatusCode? = HttpStatusCode.OK

    private val api = AsmrApi(
        client = HttpClient(MockEngine { req ->
            when {
                req.url.encodedPath != "/api/auth/me" -> respond("""{"error":"invalid token"}""", HttpStatusCode.Unauthorized, json)
                req.method == HttpMethod.Post -> respond("""{"user":{"loggedIn":true,"name":"tester"},"token":"t0ken"}""", HttpStatusCode.OK, json)
                else -> when (val status = me) {
                    null -> throw IOException("offline")
                    HttpStatusCode.OK -> respond("""{"user":{"loggedIn":true,"name":"tester"}}""", status, json)
                    else -> respond("""{"error":"invalid token"}""", status, json)
                }
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    )

    private suspend fun TestScope.loggedIn(): Pair<Library, List<ApiFailure>> {
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val library = Library(dir, dir, api)
        library.login("tester", "secret")
        val failures = mutableListOf<ApiFailure>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { library.failures.toList(failures) }
        return library to failures
    }

    @Test
    fun rejectedTokenAtStartupLogsOutAndSaysSo() = runTest {
        val (library, failures) = loggedIn()
        me = HttpStatusCode.Unauthorized

        library.checkSession()

        assertNull(library.settings.value.userName)
        assertEquals(listOf(ApiFailure(401, sessionExpired = true)), failures)
    }

    @Test
    fun validTokenOrNoConnectionKeepsTheLogin() = runTest {
        val (library, failures) = loggedIn()

        library.checkSession()
        me = null
        library.checkSession()

        assertEquals("tester", library.settings.value.userName)
        assertEquals(emptyList(), failures)
    }

    @Test
    fun tokenRejectedByARequestIsReportedAsExpiryOnly() = runTest {
        val (library, failures) = loggedIn()

        assertFails { library.playlists(1) }

        assertNull(library.settings.value.userName)
        // 匿名でのやり直しも 401 になるが、「通信に失敗しました」は重ねない
        assertEquals(listOf(ApiFailure(401, sessionExpired = true)), failures)
    }
}
