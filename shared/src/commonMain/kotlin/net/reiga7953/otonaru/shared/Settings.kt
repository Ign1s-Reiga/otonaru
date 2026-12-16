package net.reiga7953.otonaru.shared

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 画面とタグ名の表示言語（asmr.one の言語設定と同じ 3 つ）。tagKey は API の i18n キー。 */
enum class Language(val tagKey: String, val label: String) {
    JA("ja-jp", "日本語"),
    EN("en-us", "English"),
    ZH("zh-cn", "中文");

    companion object {
        val all: List<Language> = entries
    }
}

/** asmr.one のサイトの「サーバー選択」と同じ API サーバー。 */
enum class Server(val label: String, val url: String) {
    LATEST("latest", "https://api.asmr-200.com"),
    ORIGINAL("original", "https://api.asmr.one"),
    MIRROR_100("mirror-100", "https://api.asmr-100.com"),
    MIRROR_200("mirror-200", "https://api.asmr-200.com"),
    MIRROR_300("mirror-300", "https://api.asmr-300.com");

    companion object {
        val all: List<Server> = entries
    }
}

/** サイトの「ストリーミング品質」。SMOOTH は軽い m4a があればそちらを流す（サイトの既定）。 */
enum class StreamQuality { SMOOTH, QUALITY }

/** 端末ごとの設定。`<configDir>/settings.json` に保存する。 */
@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: Language = Language.JA,
    val server: Server = Server.ORIGINAL,
    /** asmr.one と同じ形の API を持つ手元のサーバーの URL。空なら使わない。 */
    val localServer: String = "",
    val forwardSeconds: Int = 30,
    val rewindSeconds: Int = 5,
    val quality: StreamQuality = StreamQuality.SMOOTH,
    /** asmr.one の「全体フィルター」。検索キーワードと同じ書き方で、一覧・検索のたびに前へ付ける（例: `$-tag:名前$`）。 */
    val globalFilter: String = "",
    /** プレイリスト一覧をカードで並べるか（false はリスト）。 */
    val playlistCards: Boolean = false,
    val userName: String? = null,
    // shortcut: トークンは平文で保存（置き場所はアプリ専用の非公開領域）。端末の共有が懸念になったら Keychain / Keystore に移す
    val token: String? = null,
)
