package net.reiga7953.otonaru.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WorksPage(val works: List<Work>, val pagination: Pagination = Pagination())

@Serializable
data class Pagination(val currentPage: Int = 1, val pageSize: Int = 0, val totalCount: Int = 0) {
    val hasNext: Boolean get() = currentPage * pageSize < totalCount
    val pageCount: Int get() = if (pageSize > 0) ((totalCount + pageSize - 1) / pageSize).coerceAtLeast(1) else 1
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
    /** 円 */
    val price: Int = 0,
    @SerialName("review_count") val reviewCount: Int = 0,
    @SerialName("rate_count") val rateCount: Int = 0,
    @SerialName("rate_count_detail") val rateCountDetail: List<RateCount> = emptyList(),
    @SerialName("has_subtitle") val hasSubtitle: Boolean = false,
    /** general / r15 / adult */
    @SerialName("age_category_string") val ageCategory: String = "",
    /** DLsite の作品ページ */
    @SerialName("source_url") val sourceUrl: String = "",
    /** asmr.one に登録された日 */
    @SerialName("create_date") val createDate: String = "",
    /** asmr.one にある、同じ作品の別の言語版 */
    @SerialName("other_language_editions_in_db") val otherEditions: List<LanguageEdition> = emptyList(),
    /** 以下はログイン中だけ入る、自分の評価・感想・視聴進捗（[ListenProgress.key]）。 */
    val userRating: Int? = null,
    @SerialName("review_text") val reviewText: String? = null,
    val progress: String? = null,
    /** ローカルサーバーの作品なら、その URL。応答には無い項目で、受け取ったときに付ける。ダウンロードの work.json にも残る。 */
    @SerialName("otonaru_server") val server: String = "",
) {
    /** 作品を一意に表す。保存先のフォルダー名にもする。 */
    val key: String get() = workKey(id, server)

    val local: Boolean get() = server.isNotEmpty()

    val listenProgress: ListenProgress? get() = ListenProgress.entries.find { it.key == progress }

    val vaNames: String get() = vas.joinToString(" / ") { it.name }

    /** 開いてよい DLsite の作品ページ。サーバーの返す URL をそのまま開かず、https の dlsite.com だけに絞る。 */
    val dlsiteUrl: String? get() = sourceUrl.takeIf { DLSITE_URL.matches(it) }
}

private val DLSITE_URL = Regex("""https://([a-z0-9-]+\.)*dlsite\.com/\S*""")

/** asmr.one の「視聴進捗」。サイトの作品ページで付けられ、お気に入りページの進捗タブで一覧できる。 */
enum class ListenProgress(val key: String) {
    MARKED("marked"),
    LISTENING("listening"),
    LISTENED("listened"),
    REPLAY("replay"),
    POSTPONED("postponed");

    companion object {
        val all: List<ListenProgress> = entries
    }
}

/** 星 [point] を付けた人数と割合（%）。 */
@Serializable
data class RateCount(@SerialName("review_point") val point: Int, val count: Int = 0, val ratio: Int = 0)

@Serializable
data class LanguageEdition(val id: Int, val lang: String = "", val title: String = "", @SerialName("source_id") val sourceId: String = "")

@Serializable
data class Va(val id: String = "", val name: String)

@Serializable
data class Tag(val id: Int = 0, val name: String, val i18n: Map<String, TagName> = emptyMap()) {
    fun label(language: Language): String = i18n[language.tagKey]?.name ?: name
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
    val streamLowQualityUrl: String? = null,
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
    /** 軽量版（m4a）の配信 URL。無い作品もある。 */
    val lowQualityUrl: String? = null,
) {
    val relativePath: String get() = if (folder.isEmpty()) title else "$folder/$title"
}

/** 作品のフォルダー階層の 1 階層ぶん。[path] は作品ルートからの相対パス（ルートは ""）。音声の無いフォルダーは出さない。 */
data class Folder(val path: String, val folders: List<String>, val tracks: List<Track>) {
    val parent: String? get() = if (path.isEmpty()) null else path.substringBeforeLast('/', "")

    fun child(name: String): String = if (path.isEmpty()) name else "$path/$name"
}

/** 作品のトラックのうち、[path] のフォルダーの中身（直下のフォルダー名と音声）。 */
fun List<Track>.folder(path: String): Folder {
    val prefix = if (path.isEmpty()) "" else "$path/"
    val folders = mapNotNull { track ->
        track.folder.takeIf { it.startsWith(prefix) && it.length > prefix.length }?.substring(prefix.length)?.substringBefore('/')
    }.distinct()
    return Folder(path, folders, filter { it.folder == path })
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
                    lowQualityUrl = node.streamLowQualityUrl,
                )
            )
        }
        else -> emptyList()
    }
}
