package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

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
    private val baseUrl: String = DEFAULT_BASE_URL,
    val client: HttpClient = defaultHttpClient(),
) {
    suspend fun works(page: Int = 1, order: Order = Order.NEWEST, keyword: String? = null): WorksPage {
        val url = URLBuilder(baseUrl).apply {
            if (keyword.isNullOrBlank()) appendPathSegments("api", "works")
            else appendPathSegments("api", "search", keyword.trim())
            parameters.append("order", order.key)
            parameters.append("sort", "desc")
            parameters.append("page", page.toString())
            parameters.append("subtitle", "0")
        }.buildString()
        return client.get(url).body()
    }

    /** オフライン用にそのまま保存できるよう生の JSON を返す。 */
    suspend fun tracksJson(workId: Int): String =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "tracks", workId.toString()) }.buildString())
            .bodyAsText()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.asmr.one"
    }
}

fun parseTracks(json: String): List<Track> = AsmrJson.decodeFromString<List<TrackNode>>(json).audioTracks()
