package net.reiga7953.otonaru.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** asmr.one アカウントのプレイリスト。id は UUID。 */
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    /** 0: 非公開 / 1: リンクを知っている人 / 2: 公開 */
    val privacy: Int = 0,
    @SerialName("works_count") val worksCount: Int = 0,
    @SerialName("user_name") val userName: String = "",
    /** 「作品がどのプレイリストに入っているか」を問い合わせたときだけ意味を持つ。 */
    val exist: Boolean = false,
    /** 一覧の応答に入っているカバー。サイトのカードもこれを出す。 */
    val mainCoverUrl: String = "",
) {
    /** サイトが自動で作る消せないプレイリスト（お気に入り・マーク済み）。 */
    val isSystem: Boolean get() = name.startsWith(SYSTEM_PREFIX)

    /** [user] が名前の変更や削除をできるか。一覧には他の人のプレイリスト（お気に入りに入れたもの）も混ざる。 */
    fun isEditableBy(user: String?): Boolean = !isSystem && userName.isNotEmpty() && userName.equals(user, ignoreCase = true)

    companion object {
        const val SYSTEM_PREFIX = "__SYS_PLAYLIST_"
        const val LIKED = "__SYS_PLAYLIST_LIKED"
        const val MARKED = "__SYS_PLAYLIST_MARKED"
    }
}

@Serializable
data class PlaylistsPage(val playlists: List<Playlist> = emptyList(), val pagination: Pagination = Pagination())
