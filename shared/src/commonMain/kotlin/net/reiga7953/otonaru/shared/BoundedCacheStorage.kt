package net.reiga7953.otonaru.shared

import io.ktor.client.plugins.cache.storage.CacheStorage
import io.ktor.client.plugins.cache.storage.CachedResponseData
import io.ktor.http.Url
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 最近使った [maxUrls] 件の URL だけを覚える HttpCache のメモリ置き場。
 * Ktor 既定の置き場は上限が無く、一覧・検索の応答まで終了まで溜め込むので、長時間の利用でメモリが増え続ける。
 */
internal class BoundedCacheStorage(private val maxUrls: Int) : CacheStorage {
    private val mutex = Mutex()
    private val entries = LinkedHashMap<Url, MutableList<CachedResponseData>>() // 先頭ほど長く使われていない

    override suspend fun store(url: Url, data: CachedResponseData) = mutex.withLock {
        val list = touch(url) ?: mutableListOf<CachedResponseData>().also { entries[url] = it }
        list.removeAll { it.varyKeys == data.varyKeys }
        list += data
        if (entries.size > maxUrls) entries.remove(entries.keys.first())
    }

    override suspend fun find(url: Url, varyKeys: Map<String, String>) = mutex.withLock {
        touch(url)?.find { data -> varyKeys.all { (key, value) -> data.varyKeys[key] == value } }
    }

    override suspend fun findAll(url: Url) = mutex.withLock { touch(url)?.toSet() ?: emptySet() }

    override suspend fun remove(url: Url, varyKeys: Map<String, String>) = mutex.withLock {
        entries[url]?.removeAll { it.varyKeys == varyKeys }
        Unit
    }

    override suspend fun removeAll(url: Url) = mutex.withLock {
        entries.remove(url)
        Unit
    }

    /** 使った URL を末尾（最新）へ移す。 */
    private fun touch(url: Url): MutableList<CachedResponseData>? = entries.remove(url)?.also { entries[url] = it }
}
