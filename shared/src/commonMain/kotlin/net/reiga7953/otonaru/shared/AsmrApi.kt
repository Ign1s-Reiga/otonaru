package net.reiga7953.otonaru.shared

import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.EncodeDefault
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile
import kotlin.random.Random

enum class Order(val key: String) {
    NEWEST("create_date"),
    POPULAR("dl_count"),
    RATING("rate_average_2dp"),
}

// 実データには null が混ざる（例: tags[].i18n.*.name）ので、既定値がある項目は null を既定値に寄せる
internal val AsmrJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true // ローカルサーバーには、文字列の id を数字で返すものがある
}

fun defaultHttpClient(): HttpClient = HttpClient { apiDefaults() }

internal fun HttpClientConfig<*>.apiDefaults() {
    expectSuccess = true
    install(ContentNegotiation) { json(AsmrJson) }
    install(HttpTimeout) { connectTimeoutMillis = 15_000 }
    // ブラウザで動くサイトと同じく、サーバーの Cache-Control（トラック一覧 4 時間など）に従って同じ要求を繰り返さない。
    // 一覧・検索は Cache-Control が無いので毎回取りに行く
    install(HttpCache) {
        publicStorage(BoundedCacheStorage(CACHED_URLS))
        privateStorage(BoundedCacheStorage(CACHED_URLS))
    }
}

/** 応答 1 件は数 KB〜数十 KB なので、数 MB に収まる。 */
private const val CACHED_URLS = 100

/** Kikoeru 互換 API。baseUrl をミラー（api.asmr-200.com 等）に差し替え可能。 */
class AsmrApi(
    baseUrl: String = DEFAULT_BASE_URL,
    val client: HttpClient = defaultHttpClient(),
    /** 作品一覧（一覧・検索・履歴）の 1 ページの件数。null ならサーバーの既定に任せる（ローカルサーバー）。 */
    private val worksPageSize: Int? = PAGE_SIZE,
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

    /** 付けているトークンがまだ使えるか（サイトと同じ GET /api/auth/me）。拒否されたら false、通信の失敗は投げる。 */
    suspend fun sessionValid(): Boolean = try {
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "auth", "me") }.buildString()) { auth() }.body<MeResponse>().user.loggedIn
    } catch (e: ClientRequestException) {
        if (e.response.status == HttpStatusCode.Unauthorized) false else throw e
    }

    /** [order] が null ならサーバーの既定の順（並び順の名前はサーバーで違い、Kikoeru は知らない名前を断る）。 */
    suspend fun works(page: Int = 1, order: Order? = Order.NEWEST, keyword: String? = null): WorksPage {
        val url = worksUrl(keyword).apply {
            if (order != null) {
                parameters.append("order", order.key)
                parameters.append("sort", "desc")
            }
            parameters.append("page", page.toString())
            parameters.append("subtitle", "0")
            worksPageSize?.let { parameters.append("pageSize", it.toString()) }
        }.buildString()
        return client.get(url) { auth() }.body()
    }

    /** [keyword] に合う作品（無ければ全部）から無作為に 1 件。並びは seed で決まり、同じ seed には同じ作品が返る。 */
    suspend fun randomWork(keyword: String?): Work? {
        val url = worksUrl(keyword).apply {
            parameters.append("order", "random")
            parameters.append("sort", "desc")
            parameters.append("seed", Random.nextInt(1, Int.MAX_VALUE).toString())
            parameters.append("page", "1")
            parameters.append("subtitle", "0")
            parameters.append("pageSize", "1")
        }.buildString()
        return client.get(url) { auth() }.body<WorksPage>().works.firstOrNull()
    }

    private fun worksUrl(keyword: String?) = URLBuilder(baseUrl).apply {
        if (keyword.isNullOrBlank()) appendPathSegments("api", "works")
        // 名前に / が入るタグ（纯爱/甜蜜 など）がある。そのまま送るとパスが分かれて 404 になる
        else appendPathSegments(listOf("api", "search", keyword.trim()), encodeSlash = true)
    }

    // --- プレイリスト（要ログイン）。エンドポイントはサイトの Web 版と同じ ---

    suspend fun playlists(page: Int): PlaylistsPage =
        client.get(url("get-playlists", "page" to page, "pageSize" to PAGE_SIZE, "filterBy" to "all")) { auth() }.body<PlaylistsPage>().at(page)

    /** 作品情報。自分の評価・感想・視聴進捗は入らない（[userWork]）。 */
    suspend fun work(id: Int): Work =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "workInfo", id.toString()) }.buildString()) { auth() }.body()

    /** 自分の評価・感想・視聴進捗も入った作品情報。サイトもログイン中の作品ページはこちらを読む。 */
    suspend fun userWork(id: Int): Work =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "work", id.toString()) }.buildString()) { auth() }.body()

    /** 視聴進捗が [progress] の作品を、付けた（更新した）のが新しい順に。 */
    suspend fun progressWorks(progress: String, page: Int): WorksPage =
        client.get(URLBuilder(baseUrl).apply {
            appendPathSegments("api", "review")
            parameters.append("order", "updated_at")
            parameters.append("sort", "desc")
            parameters.append("page", page.toString())
            parameters.append("filter", progress)
            worksPageSize?.let { parameters.append("pageSize", it.toString()) }
        }.buildString()) { auth() }.body<WorksPage>().at(page)

    /** サイトと同じく、評価・感想・進捗をまとめて送る（PUT /api/review）。 */
    suspend fun putReview(workId: Int, rating: Int?, reviewText: String?, progress: String?) {
        client.put(URLBuilder(baseUrl).apply { appendPathSegments("api", "review") }.buildString()) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ReviewRequest(workId, rating, reviewText, progress))
        }
    }

    /** 追加が新しい順。[keyword] があれば、サイトと同じ検索構文でプレイリストの中から探す。 */
    suspend fun playlistWorks(id: String, page: Int, pageSize: Int = PAGE_SIZE, keyword: String? = null): WorksPage =
        if (keyword.isNullOrBlank()) {
            client.get(url("get-playlist-works", "id" to id, "page" to page, "pageSize" to pageSize)) { auth() }.body<WorksPage>().at(page)
        } else {
            client.post(url("get-playlist-works-by-keyword")) {
                auth()
                contentType(ContentType.Application.Json)
                setBody(PlaylistSearchRequest(id, keyword.trim(), page, pageSize))
            }.body<WorksPage>().at(page)
        }

    // ログインが要る一覧の返事には currentPage があるとは限らない。無いと 1 ページ目とみなして 2 ページ目を読み続けるので、頼んだページを入れる
    private fun PlaylistsPage.at(page: Int) = copy(pagination = pagination.copy(currentPage = page))
    private fun WorksPage.at(page: Int) = copy(pagination = pagination.copy(currentPage = page))

    /** 自分のプレイリストを、[workId] が入っているか（exist）付きで返す。追加先を選ぶ画面用なので、1 ページに収まらなくても全部読む。 */
    suspend fun playlistsContaining(workId: Int): List<Playlist> = buildList {
        var page = 1
        do {
            val result = client.get(
                url("get-work-exist-status-in-my-playlists", "workID" to workId, "page" to page, "pageSize" to PAGE_SIZE, "version" to 2),
            ) { auth() }.body<PlaylistsPage>().at(page++)
            addAll(result.playlists)
        } while (result.pagination.hasNext && result.playlists.isNotEmpty())
    }

    /** 自分で作ったプレイリスト（作品の追加先を選ぶ画面用）。サイトと同じ filterBy=owned で、1 ページに収まらなくても全部読む。 */
    suspend fun ownedPlaylists(): List<Playlist> = buildList {
        var page = 1
        do {
            val result = client.get(
                url("get-playlists", "page" to page, "pageSize" to PAGE_SIZE, "filterBy" to "owned"),
            ) { auth() }.body<PlaylistsPage>().at(page++)
            addAll(result.playlists)
        } while (result.pagination.hasNext && result.playlists.isNotEmpty())
    }

    /** まとめて追加する。サイトのプレイリスト編集の「作品をインポート」も、1 回の要求で何件も送っている。 */
    suspend fun addToPlaylist(id: String, workIds: List<Int>) {
        client.post(url("add-works-to-playlist")) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(PlaylistWorksRequest(id, workIds))
        }
    }

    suspend fun createPlaylist(name: String, locale: String) {
        client.post(url("create-playlist")) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(CreatePlaylistRequest(name, privacy = 0, locale, description = "", works = emptyList()))
        }
    }

    /**
     * 名前だけを変える。サイトの編集と同じ API は公開範囲と説明も一緒に書き換えるので、先に今の値を読んで送り直す。
     * 読めなければ（項目が無いときも）送らずに失敗させ、サイトで付けた説明を消さない。
     */
    suspend fun renamePlaylist(id: String, name: String) {
        val current: PlaylistMetadata = client.get(url("get-playlist-metadata", "id" to id)) { auth() }.body()
        client.post(url("edit-playlist-metadata")) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(EditPlaylistRequest(id, PlaylistMetadata(name, current.privacy, current.description)))
        }
    }

    suspend fun deletePlaylist(id: String) {
        client.post(url("delete-playlist")) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(DeletePlaylistRequest(id))
        }
    }

    suspend fun setInPlaylist(id: String, workId: Int, include: Boolean) {
        client.post(url(if (include) "add-works-to-playlist" else "remove-works-from-playlist")) {
            auth()
            contentType(ContentType.Application.Json)
            setBody(PlaylistWorksRequest(id, listOf(workId)))
        }
    }

    private fun url(action: String, vararg params: Pair<String, Any>) = URLBuilder(baseUrl).apply {
        appendPathSegments("api", "playlist", action)
        params.forEach { (key, value) -> parameters.append(key, value.toString()) }
    }.buildString()

    /** ローカルサーバーの作品情報。Kikoeru の workInfo は RJ 番号しか取らないので、読めなければ番号で引ける work から読む（つながらないときは、もう一度待たない）。 */
    suspend fun localWork(id: Int): Work = try {
        work(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        throw e
    } catch (_: Exception) {
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "work", id.toString()) }.buildString()).body()
    }

    /** 候補に使う全件の一覧（/api/tags/ など）。サイトの検索欄と同じく、まとめて取って手元で絞り込む。タグとサークルは 4 時間キャッシュされる。 */
    internal suspend fun names(kind: SuggestionKind): List<NamedEntry> =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "${kind.namespace}s", "") }.buildString()).body()

    /** オフライン用にそのまま保存できるよう生の JSON を返す。 */
    suspend fun tracksJson(workId: Int): String =
        client.get(URLBuilder(baseUrl).apply { appendPathSegments("api", "tracks", workId.toString()) }.buildString()) { auth() }
            .bodyAsText()

    companion object {
        val DEFAULT_BASE_URL = Server.ORIGINAL.url
        // 要求の回数を減らすため、サイトで選べる最大にする。プレイリストはこれより大きく頼んでも 96 件で切れ、次のページとずれる。
        // 作品一覧はもっと大きくても返るが、1 回の応答が重くなって最初の表示が遅れる
        private const val PAGE_SIZE = 96
    }
}

enum class LoginError { WRONG_CREDENTIALS, INVALID_INPUT, OTHER }

class LoginException(val reason: LoginError, val status: Int) : Exception("login failed: $reason ($status)")

@Serializable
private class LoginRequest(val name: String, val password: String)

@Serializable
private class LoginResponse(val token: String)

@Serializable
private class MeResponse(val user: MeUser)

@Serializable
private class MeUser(val loggedIn: Boolean = false)

@Serializable
private class CreatePlaylistRequest(
    val name: String,
    val privacy: Int,
    val locale: String,
    val description: String,
    val works: List<Int>,
)

/** サイトがプレイリスト内検索で送る項目。並び順などはサイトの既定のまま送る。 */
@Serializable
private class PlaylistSearchRequest(
    val id: String,
    val keyword: String,
    val page: Int,
    val pageSize: Int,
    @EncodeDefault val orderBy: String = "create_date",
    @EncodeDefault val sort: String = "desc",
    @EncodeDefault val subtitlesOnly: Boolean = false,
    @EncodeDefault val localSubtitledWorks: List<Int> = emptyList(),
    @EncodeDefault val includeTranslationWorks: Boolean = true,
)

/** プレイリストの編集で読み書きする項目。書き戻すものなので、応答に無いときに既定値で埋めない。 */
@Serializable
private class PlaylistMetadata(val name: String, val privacy: Int, val description: String?)

@Serializable
private class EditPlaylistRequest(val id: String, val data: PlaylistMetadata)

@Serializable
private class DeletePlaylistRequest(val id: String)

@Serializable
private class PlaylistWorksRequest(val id: String, val works: List<Int>)

@Serializable
private class ReviewRequest(
    @SerialName("work_id") val workId: Int,
    val rating: Int?,
    @SerialName("review_text") val reviewText: String?,
    val progress: String?,
)

/** [localServer] は、その URL のローカルサーバーの応答のときだけ渡す（[Work.server]）。 */
internal fun parseTracks(json: String, localServer: String = ""): List<Track> {
    val nodes = AsmrJson.decodeFromString<List<TrackNode>>(json)
    if (localServer.isNotEmpty()) return nodes.map { it.fromLocalServer(localServer) }.audioTracks()
    // ローカルサーバーのために Android で平文を許しているので、asmr.one の音声は配信元がどこでも https で取る
    return nodes.audioTracks().mapNotNull {
        val stream = https(it.streamUrl) ?: return@mapNotNull null
        it.copy(streamUrl = stream, downloadUrl = https(it.downloadUrl) ?: stream, lowQualityUrl = it.lowQualityUrl?.let(::https))
    }
}

/** http(s) 以外は null（理由は [resolveUrl] と同じ）。 */
internal fun https(url: String): String? = when {
    url.startsWith("https://", ignoreCase = true) -> url
    url.startsWith("http://", ignoreCase = true) -> "https://" + url.drop(7)
    else -> null
}
