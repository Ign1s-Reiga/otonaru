package net.reiga7953.otonaru.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WorksPage(val works: List<Work>, val pagination: Pagination)

@Serializable
data class Pagination(val currentPage: Int, val pageSize: Int, val totalCount: Int) {
    val hasNext: Boolean get() = currentPage * pageSize < totalCount
}

@Serializable
data class Work(
    val id: Int,
    val title: String,
    /** サークル名 */
    val name: String = "",
    @SerialName("source_id") val sourceId: String = "",
    val vas: List<Va> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val mainCoverUrl: String = "",
    val thumbnailCoverUrl: String = "",
    @SerialName("rate_average_2dp") val rating: Double = 0.0,
    @SerialName("dl_count") val dlCount: Int = 0,
    val duration: Int? = null,
    @SerialName("release") val releaseDate: String = "",
) {
    val vaNames: String get() = vas.joinToString(" / ") { it.name }
}

@Serializable
data class Va(val id: String, val name: String)

@Serializable
data class Tag(val id: Int, val name: String, val i18n: Map<String, TagName> = emptyMap()) {
    val displayName: String get() = i18n["ja-jp"]?.name ?: name
}

@Serializable
data class TagName(val name: String? = null)

/** /api/tracks のツリー。folder は children を持ち、それ以外はファイル。 */
@Serializable
internal data class TrackNode(
    val type: String,
    val title: String,
    val hash: String? = null,
    val mediaStreamUrl: String? = null,
    val mediaDownloadUrl: String? = null,
    val duration: Double? = null,
    val size: Long? = null,
    val children: List<TrackNode> = emptyList(),
)

/**
 * 再生・ダウンロード対象の音声ファイル。folder は作品ルートからの相対フォルダ。
 * id は API の hash（Swift で NSObject.hash と衝突するため改名）。
 */
data class Track(
    val id: String,
    val title: String,
    val folder: String,
    val streamUrl: String,
    val downloadUrl: String,
    val duration: Double,
    val size: Long,
) {
    val relativePath: String get() = if (folder.isEmpty()) title else "$folder/$title"
}

internal fun List<TrackNode>.audioTracks(folder: String = ""): List<Track> = flatMap { node ->
    when (node.type) {
        "folder" -> node.children.audioTracks(if (folder.isEmpty()) node.title else "$folder/${node.title}")
        "audio" -> {
            val stream = node.mediaStreamUrl ?: return@flatMap emptyList()
            listOf(
                Track(
                    id = node.hash ?: stream,
                    title = node.title,
                    folder = folder,
                    streamUrl = stream,
                    downloadUrl = node.mediaDownloadUrl ?: stream,
                    duration = node.duration ?: 0.0,
                    size = node.size ?: 0,
                )
            )
        }
        else -> emptyList()
    }
}
