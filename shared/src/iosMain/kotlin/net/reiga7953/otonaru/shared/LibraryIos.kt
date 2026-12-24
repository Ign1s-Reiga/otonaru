package net.reiga7953.otonaru.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// Swift から StateFlow を購読するための薄い橋渡し。戻り値を呼ぶと購読をやめる。

fun Library.watchProgress(onChange: (Map<String, Float>) -> Unit): () -> Unit = watch(progress, onChange)

fun Library.watchDeletions(onChange: (Int) -> Unit): () -> Unit = watch(deletions, onChange)

fun Library.watchFailures(onChange: (ApiFailure) -> Unit): () -> Unit = watch(failures, onChange)

fun Library.watchSettings(onChange: (Settings) -> Unit): () -> Unit = watch(settings, onChange)

fun Library.watchDownloadServer(onChange: (String?) -> Unit): () -> Unit = watch(downloadServer, onChange)

private fun <T> watch(flow: Flow<T>, onChange: (T) -> Unit): () -> Unit {
    val job = CoroutineScope(Dispatchers.Main).launch { flow.collect { onChange(it) } }
    return { job.cancel() }
}
