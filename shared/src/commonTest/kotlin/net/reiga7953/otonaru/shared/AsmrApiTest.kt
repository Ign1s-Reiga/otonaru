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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AsmrApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val authHeaders = mutableListOf<String?>()

    private fun api(loginStatus: HttpStatusCode) = AsmrApi(
        client = HttpClient(MockEngine { req ->
            authHeaders += req.headers[HttpHeaders.Authorization]
            when (req.url.encodedPath) {
                "/api/auth/me" -> respond("""{"user":{"loggedIn":true,"name":"tester"},"token":"t0ken"}""", loginStatus, json)
                else -> respond("""{"works":[],"pagination":{"currentPage":1,"pageSize":20,"totalCount":0}}""", HttpStatusCode.OK, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    )

    @Test
    fun loginReturnsTokenAndLaterRequestsSendIt() = runTest {
        val api = api(HttpStatusCode.OK)

        api.token = api.login("tester", "secret")
        api.works()

        assertEquals("t0ken", api.token)
        assertEquals("Bearer t0ken", authHeaders.last())
    }

    @Test
    fun wrongPasswordIsReportedAsWrongCredentials() = runTest {
        val e = assertFailsWith<LoginException> { api(HttpStatusCode.Unauthorized).login("tester", "wrong") }

        assertEquals(LoginError.WRONG_CREDENTIALS, e.reason)
    }
}
