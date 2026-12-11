package net.reiga7953.otonaru.ui

import androidx.compose.runtime.staticCompositionLocalOf
import net.reiga7953.otonaru.shared.Language
import net.reiga7953.otonaru.shared.LoginError
import net.reiga7953.otonaru.shared.LoginException
import net.reiga7953.otonaru.shared.Order
import net.reiga7953.otonaru.shared.StreamQuality
import net.reiga7953.otonaru.shared.ThemeMode

/** 画面の文言。設定の言語（asmr.one と同じ日本語・English・中文）で切り替える。 */
class Strings(
    val language: Language,
    val home: String,
    val downloads: String,
    val settings: String,
    val back: String,
    val searchPlaceholder: String,
    val clearSearch: String,
    val newest: String,
    val popular: String,
    val topRated: String,
    val rating: String,
    val retry: String,
    val noWorks: String,
    val noDownloads: String,
    val play: String,
    val pause: String,
    val next: String,
    val previous: String,
    val nowPlaying: String,
    val downloadAll: String,
    val download: String,
    val downloaded: String,
    val downloadFailed: String,
    val rewindBy: (Int) -> String,
    val forwardBy: (Int) -> String,
    val account: String,
    val login: String,
    val loginHint: String,
    val loggedIn: String,
    val logout: String,
    val userName: String,
    val password: String,
    val cancel: String,
    val wrongCredentials: String,
    val invalidInput: String,
    val loginFailed: (Int) -> String,
    val general: String,
    val languageLabel: String,
    val server: String,
    val theme: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val player: String,
    val forwardSeek: String,
    val rewindSeek: String,
    val seconds: (Int) -> String,
    val streamingQuality: String,
    val qualityFirst: String,
    val smoothFirst: String,
    val vlcMissing: String,
)

val JaStrings = Strings(
    language = Language.JA,
    home = "ホーム",
    downloads = "ダウンロード",
    settings = "設定",
    back = "戻る",
    searchPlaceholder = "タイトル・サークル・声優・タグ",
    clearSearch = "検索をクリア",
    newest = "新着",
    popular = "人気",
    topRated = "高評価",
    rating = "評価",
    retry = "再試行",
    noWorks = "作品が見つかりません",
    noDownloads = "ダウンロードした作品はありません",
    play = "再生",
    pause = "一時停止",
    next = "次へ",
    previous = "前へ",
    nowPlaying = "再生中",
    downloadAll = "すべてダウンロード",
    download = "ダウンロード",
    downloaded = "ダウンロード済み",
    downloadFailed = "失敗。再試行",
    rewindBy = { "${it}秒戻る" },
    forwardBy = { "${it}秒進む" },
    account = "アカウント",
    login = "ログイン",
    loginHint = "asmr.one のアカウントでログイン",
    loggedIn = "ログイン中",
    logout = "ログアウト",
    userName = "ユーザー名",
    password = "パスワード",
    cancel = "キャンセル",
    wrongCredentials = "ユーザー名またはパスワードが違います",
    invalidInput = "ユーザー名とパスワードは 5 文字以上で入力してください",
    loginFailed = { "ログインできませんでした（$it）" },
    general = "一般",
    languageLabel = "言語",
    server = "サーバー",
    theme = "テーマ",
    themeSystem = "システム",
    themeLight = "ライト",
    themeDark = "ダーク",
    player = "プレイヤー",
    forwardSeek = "早送りの秒数",
    rewindSeek = "巻き戻しの秒数",
    seconds = { "$it 秒" },
    streamingQuality = "ストリーミング品質",
    qualityFirst = "音質優先",
    smoothFirst = "なめらかさ優先",
    vlcMissing = "再生には VLC 3.x (64bit) が必要です。https://www.videolan.org からインストールしてください。",
)

val EnStrings = Strings(
    language = Language.EN,
    home = "Home",
    downloads = "Downloads",
    settings = "Settings",
    back = "Back",
    searchPlaceholder = "Title, circle, voice actor, tag",
    clearSearch = "Clear search",
    newest = "Newest",
    popular = "Popular",
    topRated = "Top rated",
    rating = "Rating",
    retry = "Retry",
    noWorks = "No works found",
    noDownloads = "No downloaded works",
    play = "Play",
    pause = "Pause",
    next = "Next",
    previous = "Previous",
    nowPlaying = "Now playing",
    downloadAll = "Download all",
    download = "Download",
    downloaded = "Downloaded",
    downloadFailed = "Failed. Retry",
    rewindBy = { "Back $it seconds" },
    forwardBy = { "Forward $it seconds" },
    account = "Account",
    login = "Log in",
    loginHint = "Log in with your asmr.one account",
    loggedIn = "Logged in",
    logout = "Log out",
    userName = "Username",
    password = "Password",
    cancel = "Cancel",
    wrongCredentials = "Incorrect username or password",
    invalidInput = "Username and password must be at least 5 characters",
    loginFailed = { "Couldn't log in ($it)" },
    general = "General",
    languageLabel = "Language",
    server = "Server",
    theme = "Theme",
    themeSystem = "System",
    themeLight = "Light",
    themeDark = "Dark",
    player = "Player",
    forwardSeek = "Forward seek time",
    rewindSeek = "Rewind seek time",
    seconds = { "$it seconds" },
    streamingQuality = "Streaming quality",
    qualityFirst = "Quality first",
    smoothFirst = "Smooth first",
    vlcMissing = "Playback needs VLC 3.x (64-bit). Install it from https://www.videolan.org.",
)

val ZhStrings = Strings(
    language = Language.ZH,
    home = "首页",
    downloads = "下载",
    settings = "设置",
    back = "返回",
    searchPlaceholder = "标题、社团、声优、标签",
    clearSearch = "清除搜索",
    newest = "最新",
    popular = "热门",
    topRated = "高评分",
    rating = "评分",
    retry = "重试",
    noWorks = "没有找到作品",
    noDownloads = "没有已下载的作品",
    play = "播放",
    pause = "暂停",
    next = "下一首",
    previous = "上一首",
    nowPlaying = "正在播放",
    downloadAll = "全部下载",
    download = "下载",
    downloaded = "已下载",
    downloadFailed = "下载失败，重试",
    rewindBy = { "后退 $it 秒" },
    forwardBy = { "快进 $it 秒" },
    account = "账户",
    login = "登录",
    loginHint = "使用 asmr.one 账户登录",
    loggedIn = "已登录",
    logout = "退出登录",
    userName = "用户名",
    password = "密码",
    cancel = "取消",
    wrongCredentials = "用户名或密码错误",
    invalidInput = "用户名和密码至少需要 5 个字符",
    loginFailed = { "登录失败（$it）" },
    general = "通用",
    languageLabel = "语言",
    server = "服务器",
    theme = "主题",
    themeSystem = "跟随系统",
    themeLight = "浅色",
    themeDark = "深色",
    player = "播放器",
    forwardSeek = "快进时间",
    rewindSeek = "后退时间",
    seconds = { "$it 秒" },
    streamingQuality = "串流音质",
    qualityFirst = "音质优先",
    smoothFirst = "流畅优先",
    vlcMissing = "播放需要 VLC 3.x（64 位）。请从 https://www.videolan.org 安装。",
)

fun stringsFor(language: Language): Strings = when (language) {
    Language.JA -> JaStrings
    Language.EN -> EnStrings
    Language.ZH -> ZhStrings
}

val LocalStrings = staticCompositionLocalOf { JaStrings }

fun Strings.label(order: Order): String = when (order) {
    Order.NEWEST -> newest
    Order.POPULAR -> popular
    Order.RATING -> topRated
}

fun Strings.label(theme: ThemeMode): String = when (theme) {
    ThemeMode.SYSTEM -> themeSystem
    ThemeMode.LIGHT -> themeLight
    ThemeMode.DARK -> themeDark
}

fun Strings.label(quality: StreamQuality): String = when (quality) {
    StreamQuality.QUALITY -> qualityFirst
    StreamQuality.SMOOTH -> smoothFirst
}

fun Strings.loginError(error: Throwable): String = when ((error as? LoginException)?.reason) {
    LoginError.WRONG_CREDENTIALS -> wrongCredentials
    LoginError.INVALID_INPUT -> invalidInput
    LoginError.OTHER -> loginFailed((error as LoginException).status)
    null -> error.message ?: error.toString()
}
