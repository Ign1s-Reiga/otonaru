package net.reiga7953.otonaru.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Swift から StateFlow を購読するための薄い橋渡し。戻り値を呼ぶと購読をやめる。 */
fun Library.watchProgress(onChange: (Map<String, Float>) -> Unit): () -> Unit {
    val job = CoroutineScope(Dispatchers.Main).launch { progress.collect { onChange(it) } }
    return { job.cancel() }
}
