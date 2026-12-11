package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.io.buffered
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * aria2 風の分割ダウンローダー（iOS でも動くよう純 Kotlin で実装）。
 * - HTTP Range で最大 [connections] 本に分割して並列取得
 * - 各分割は `<dest>.partN` に追記されるので、中断・失敗しても次回は続きから再開
 *   （サイズや ETag が前回と違えば、別のファイルとみなして分割を捨てる）
 * - Range 非対応のサーバーでは 1 本で取得
 * - 全分割が揃ってから結合し、完成ファイルはアトミックに配置（途中のファイルが dest に現れない）
 */
@OptIn(ExperimentalAtomicApi::class)
class SegmentedDownloader(
    private val client: HttpClient,
    private val connections: Int = 8,
    private val minSegmentSize: Long = 1L shl 20,
    private val retries: Int = 5,
) {
    private class Segment(val part: Path, val start: Long, val end: Long) {
        val length get() = end - start + 1
    }

    /** onProgress(downloaded, total)。total が不明な場合は -1。 */
    suspend fun download(url: String, dest: Path, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        if (SystemFileSystem.exists(dest)) return
        dest.parent?.let { SystemFileSystem.createDirectories(it) }

        val probe = probe(url)
        val total = probe.total
        val meta = Path("$dest.meta")
        if (readOrNull(meta) != probe.identity) {
            repeat(connections) { SystemFileSystem.delete(Path("$dest.part$it"), mustExist = false) }
            SystemFileSystem.sink(meta).buffered().use { it.writeString(probe.identity) }
        }
        val segments = if (total == null) {
            listOf(Segment(Path("$dest.part0"), 0, -1))
        } else {
            val count = (total / minSegmentSize).coerceIn(1, connections.toLong()).toInt()
            val size = (total + count - 1) / count
            (0 until count).map { i ->
                Segment(Path("$dest.part$i"), i * size, minOf((i + 1) * size, total) - 1)
            }
        }

        val done = AtomicLong(segments.sumOf { sizeOf(it.part) })
        val report = { n: Long -> onProgress(done.addAndFetch(n), total ?: -1) }
        coroutineScope {
            segments.map { async { fetchWithRetry(url, it, ranged = total != null, report) } }.awaitAll()
        }

        if (segments.size == 1) {
            SystemFileSystem.atomicMove(segments[0].part, dest)
        } else {
            val tmp = Path("$dest.tmp")
            SystemFileSystem.sink(tmp).buffered().use { out ->
                segments.forEach { seg -> SystemFileSystem.source(seg.part).buffered().use { it.transferTo(out) } }
            }
            SystemFileSystem.atomicMove(tmp, dest)
            segments.forEach { SystemFileSystem.delete(it.part, mustExist = false) }
        }
        SystemFileSystem.delete(meta, mustExist = false)
    }

    /** total は Range 非対応なら null。identity は同じファイルかどうかの判定用（サイズ・ETag・Last-Modified）。 */
    private class Probe(val total: Long?, val identity: String)

    /** `Range: bytes=0-0` を投げ、206 なら Content-Range から全体サイズを得る。 */
    private suspend fun probe(url: String): Probe =
        client.prepareGet(url) { header(HttpHeaders.Range, "bytes=0-0") }.execute { resp ->
            // エラー応答を「別のファイル」と取り違えると、再開用の分割を捨ててしまう
            check(resp.status.isSuccess()) { "ダウンロードに失敗しました: ${resp.status}" }
            val total = resp.headers[HttpHeaders.ContentRange]?.substringAfterLast('/')?.toLongOrNull()
                ?.takeIf { resp.status == HttpStatusCode.PartialContent }
            Probe(total, listOfNotNull(total, resp.headers[HttpHeaders.ETag], resp.headers[HttpHeaders.LastModified]).joinToString(" "))
        }

    private fun readOrNull(path: Path): String? =
        if (SystemFileSystem.exists(path)) SystemFileSystem.source(path).buffered().use { it.readString() } else null

    private suspend fun fetchWithRetry(url: String, seg: Segment, ranged: Boolean, report: (Long) -> Unit) {
        var attempt = 0
        while (true) {
            try {
                return fetch(url, seg, ranged, report)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++attempt >= retries) throw e
                delay(1_000L * attempt)
            }
        }
    }

    private suspend fun fetch(url: String, seg: Segment, ranged: Boolean, report: (Long) -> Unit) {
        var have = sizeOf(seg.part)
        if (ranged && have > seg.length) { // 壊れた分割は捨てて取り直す
            SystemFileSystem.delete(seg.part)
            report(-have)
            have = 0
        }
        if (ranged && have == seg.length) return
        if (!ranged && have > 0) report(-have) // Range 非対応は最初から取り直す
        client.prepareGet(url) {
            if (ranged) header(HttpHeaders.Range, "bytes=${seg.start + have}-${seg.end}")
        }.execute { resp ->
            // エラーページを音声として保存しないよう、成功以外は失敗にする（クライアントの expectSuccess に頼らない）
            check(resp.status.isSuccess()) { "ダウンロードに失敗しました: ${resp.status}" }
            check(!ranged || resp.status == HttpStatusCode.PartialContent) { "Range 要求に ${resp.status} が返りました" }
            val body = resp.bodyAsChannel()
            SystemFileSystem.sink(seg.part, append = ranged).buffered().use { out ->
                while (!body.exhausted()) {
                    val chunk = body.readBuffer(CHUNK_SIZE)
                    report(chunk.transferTo(out))
                }
            }
        }
        if (ranged) check(sizeOf(seg.part) == seg.length) { "${seg.part} が途中で切れました" }
    }

    private fun sizeOf(path: Path): Long = SystemFileSystem.metadataOrNull(path)?.size ?: 0

    private companion object {
        const val CHUNK_SIZE = 64L * 1024
    }
}
