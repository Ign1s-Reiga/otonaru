package net.reiga7953.otonaru.shared

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLPath
import io.ktor.http.hostWithPort
import io.ktor.http.protocolWithAuthority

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
 * 次のページがあると言えるときだけ続きを読む。ページ送りの項目が無いか、頼んだページと違うものを返すサーバーでは、
 * 1 回の応答を全部とみなす（そのまま信じると、同じページを読み続ける）。
 */
internal fun WorksPage.fromLocalServer(baseUrl: String, page: Int): WorksPage = WorksPage(
    works.map { it.fromLocalServer(baseUrl) },
    pagination.takeIf { it.pageSize > 0 && it.currentPage == page && works.isNotEmpty() } ?: Pagination(page),
)
