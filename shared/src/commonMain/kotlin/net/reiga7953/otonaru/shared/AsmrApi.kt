package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile

enum class Order(val key: String) {
    NEWEST("create_date"),
    POPULAR("dl_count"),
    RATING("rate_average_2dp"),
}

// 実データには null が混ざる（例: tags[].i18n.*.name）ので、既定値がある項目は null を既定値に寄せる
internal val AsmrJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

fun defaultHttpClient(): HttpClient = HttpClient {
    expectSuccess = true
    install(ContentNegotiation) { json(AsmrJson) }
    install(HttpTimeout) { connectTimeoutMillis = 15_000 }
}

/** Kikoeru 互換 API。baseUrl をミラー（api.asmr-200.com 等）に差し替え可能。 */
class AsmrApi(
    baseUrl: String = DEFAULT_BASE_URL,
    val client: HttpClient = defaultHttpClient(),
) {
    @Volatile
    var baseUrl: String = baseUrl

    /** ログイン中は API 要求に Bearer トークンを付ける。 */
    @Volatile
    var token: String? = null

    private fun HttpRequestBuilder.auth() {
        token?.let { bearerAuth(it) }
    }

    /** 成功時はトークンを返す。失敗は理由付きの [LoginException]（文言は画面側の言語で作る）。 */
    suspend fun login(name: String, password: String): String = try {
        client.post(URLBuilder(baseUrl).apply { appendPathSegments("api", "auth", "me") }.buildString()) {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(name, password))
        }.body<LoginResponse>().token
    } catch (e: ClientRequestException) {
        val reason = when (e.response.status) {
            HttpStatusCode.Unauthorized -> LoginError.WRONG_CREDENTIALS
            HttpStatusCode.UnprocessableEntity -> LoginError.INVALID_INPUT
            else -> LoginError.OTHER
        }
        throw LoginException(reason, e.response.status.value)
    }

    suspend fun works(page: Int = 1, order: Order = Order.NEWEST, keyword: String? = null): WorksPage {
        val url = URLBuilder(baseUrl).apply {
            if (keyword.isNullOrBlank()) appendPathSegments("api", "works")
            else appendPathSegments("api", "search", keyword.trim())
            parameters.append("order", order.key)
            parameters.append("sort", "desc")
            parameters.append("page", page.toString())
            parameters.append("subtitle", "0")
        }.buildString()
        return client.get(url) { auth() }.body()
    }

    /** オフライン用にそのまま保存できるよう生の JSON を返す。 */
    suspend fun tracksJson(workId: Int): String =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "tracks", workId.toString()) }.buildString()) { auth() }
            .bodyAsText()

    companion object {
        val DEFAULT_BASE_URL = Server.ORIGINAL.url
    }
}

enum class LoginError { WRONG_CREDENTIALS, INVALID_INPUT, OTHER }

class LoginException(val reason: LoginError, val status: Int) : Exception("login failed: $reason ($status)")

@Serializable
private class LoginRequest(val name: String, val password: String)

@Serializable
private class LoginResponse(val token: String)

fun parseTracks(json: String): List<Track> = AsmrJson.decodeFromString<List<TrackNode>>(json).audioTracks()
