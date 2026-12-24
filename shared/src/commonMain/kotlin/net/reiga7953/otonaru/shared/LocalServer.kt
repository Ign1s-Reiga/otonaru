package net.reiga7953.otonaru.shared

import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import io.ktor.http.hostWithPort
import io.ktor.http.protocolWithAuthority
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

// ローカルサーバー（Kikoeru など、asmr.one と同じ形の API を持つ手元のサーバー）の応答を、asmr.one と同じ形にそろえる。

internal const val LOCAL_PREFIX = "local-"

/** 作品が、設定中のローカルサーバーのものではない。[notSet] はローカルサーバーを設定していない（消した）とき。文言は画面側の言語で作る。 */
class LocalServerException(val notSet: Boolean) :
    IllegalStateException(if (notSet) "no local server is set" else "not a work of the current local server")

/** ローカルサーバー [server] の番号に付ける印。サーバーを変えても前のサーバーの保存分と混ざらないよう、ホスト（とパス）を入れる。 */
private fun localPrefix(server: String): String {
    val url = Url(server)
    return LOCAL_PREFIX + safeName(url.hostWithPort + url.encodedPath.trimEnd('/')).lowercase() + "-"
}

/** [Work.key]。ローカルサーバー（[server] が空でない）の番号は asmr.one や他のサーバーの別の作品と重なりうるので、印を付けて分ける。 */
fun workKey(id: Int, server: String): String = if (server.isEmpty()) id.toString() else localPrefix(server) + id

/** 入力された URL をそろえる（http:// は省ける）。空なら空のまま、URL として読めなければ null。 */
internal fun normalizeServerUrl(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    val url = if ("://" in trimmed) trimmed else "http://$trimmed"
    val parsed = runCatching { Url(url) }.getOrNull() ?: return null
    val host = url.substringAfter("://").trim('/') // Url はホストが無いと localhost で補う
    val valid = parsed.protocol in listOf(URLProtocol.HTTP, URLProtocol.HTTPS) && host.isNotEmpty() && ' ' !in host
    return if (valid) url.trimEnd('/') else null
}

private val SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://")

/**
 * サーバーが返した URL。Kikoeru は / から始まるパスだけを返し、ファイル名の日本語や空白も符号化しない。
 * # はそこで URL が切れ、符号でない % は読めない URL になるので、どちらもファイル名の文字とみなす。
 * http(s) 以外は null。プレイヤー（VLC）は file:// や smb:// も開くので、端末のファイルや LAN の共有を開かせない。
 */
internal fun resolveUrl(baseUrl: String, url: String): String? {
    val scheme = SCHEME.find(url)?.groupValues?.get(1)?.lowercase()
    if (scheme != null && scheme != "http" && scheme != "https") return null
    val absolute = when {
        scheme != null -> url
        url.startsWith("/") -> Url(baseUrl).protocolWithAuthority + url
        else -> "$baseUrl/$url"
    }
    return Regex("[^!-~]+|#|%(?![0-9a-fA-F]{2})").replace(absolute) { it.value.encodeURLPath() }
}

/** カバーの URL が無ければ、asmr.one・Kikoeru とも同じ場所にあるものを使う。 */
internal fun Work.fromLocalServer(baseUrl: String): Work {
    val cover = mainCoverUrl.ifEmpty { "api/cover/$id" } // / を付けず、設定した URL のパスの下から取る
    return copy(
        server = baseUrl,
        mainCoverUrl = resolveUrl(baseUrl, cover).orEmpty(),
        thumbnailCoverUrl = resolveUrl(baseUrl, thumbnailCoverUrl.ifEmpty { cover }).orEmpty(),
    )
}

/** トラックの id も asmr.one と重なりうるので印を付ける。配信 URL が無ければ hash から作る（古い Kikoeru）。 */
internal fun TrackNode.fromLocalServer(baseUrl: String): TrackNode {
    val stream = mediaStreamUrl ?: hash?.let { "api/media/stream/$it" }
    return copy(
        hash = (hash ?: stream)?.let { localPrefix(baseUrl) + it },
        mediaStreamUrl = stream?.let { resolveUrl(baseUrl, it) },
        mediaDownloadUrl = mediaDownloadUrl?.let { resolveUrl(baseUrl, it) },
        streamLowQualityUrl = streamLowQualityUrl?.let { resolveUrl(baseUrl, it) },
        children = children.map { it.fromLocalServer(baseUrl) },
    )
}

/**
 * [downloadOnServer] を頼めるサーバーか。フォークの名前や版ではなく、同期の API が答えるかで見分ける（同じ機能を取り込んだ別のフォークでも使える）。
 * つながらないときも false。
 */
internal suspend fun AsmrApi.canDownloadOnServer(): Boolean = try {
    client.get("$baseUrl/api/syncer/task").body<SyncResponse>().success
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/**
 * ローカルサーバーに [tree] のファイルを [host]（asmr.one）から自分でダウンロードさせる。Kikoeru（Number178 版）の「同期」機能で、
 * 作品は最初のローカルの媒体庫の [code] フォルダーに入る。頼めないサーバー（機能が無い・ログインが要る・媒体庫が無い）なら false。
 * shortcut: サーバーは 1 ファイルの失敗を知らせず、終わっても自分では一覧に載せない。進み具合を出すなら GET /api/syncer/task を読む。
 */
internal suspend fun AsmrApi.downloadOnServer(code: String, host: String, tree: List<TrackNode>): Boolean {
    try {
        val folder = client.get("$baseUrl/api/config/admin").body<ServerConfigResponse>().config.rootFolders.firstOrNull { it.type == "local" }
            ?: return false
        return client.post("$baseUrl/api/syncer") {
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(host, code, folder.name, overwrite = false, treeTracks = tree))
        }.body<SyncResponse>().success
    } catch (e: ResponseException) {
        return when {
            e.response.status.value in listOf(401, 403, 404) -> false
            "same code task" in e.response.bodyAsText() -> true // 前に頼んだ分をまだダウンロードしている
            else -> throw e
        }
    }
}

/**
 * サーバーに渡す分だけのツリー。サーバーは名前をそのままパスにつなぐので、フォルダーの外を指せないようにする。
 * 同じパスの 2 つ目は「もうある」と飛ばされるので、同じフォルダーの中で名前が重なったら _ を足して分ける（Windows に合わせ、大文字と小文字は区別しない）。
 * # も置き換える。Windows の Kikoeru はパスの最後の名前からだけ # を消すので、# の付いたフォルダーの中に書き込めなくなる。
 */
internal fun List<TrackNode>.forServer(): List<TrackNode> {
    val used = mutableSetOf<String>()
    return mapNotNull { node ->
        var title = safeName(node.title.replace('#', '_'))
        while (!used.add(title.lowercase())) title = "_$title"
        if (node.type == "folder") TrackNode("folder", title, children = node.children.forServer())
        else node.mediaDownloadUrl?.let(::https)?.let { TrackNode(node.type, title, mediaDownloadUrl = it) }
    }
}

@Serializable
private class ServerConfigResponse(val config: ServerConfig)

@Serializable
private class ServerConfig(val rootFolders: List<RootFolder> = emptyList())

/** [type] は新しい版だけにある。ローカル以外（openlist）には書き込めない。 */
@Serializable
private class RootFolder(val name: String, val type: String = "local")

@Serializable
private class SyncResponse(val success: Boolean = false)

@Serializable
private class SyncRequest(
    val host: String,
    val code: String,
    val rootFolderName: String,
    val overwrite: Boolean,
    val treeTracks: List<TrackNode>,
)

/**
 * 次のページがあると言えるときだけ続きを読む。ページ送りの項目が無いか、頼んだページと違うものを返すサーバーでは、
 * 1 回の応答を全部とみなす（そのまま信じると、同じページを読み続ける）。
 */
internal fun WorksPage.fromLocalServer(baseUrl: String, page: Int): WorksPage = WorksPage(
    works.map { it.fromLocalServer(baseUrl) },
    pagination.takeIf { it.pageSize > 0 && it.currentPage == page && works.isNotEmpty() } ?: Pagination(page),
)
