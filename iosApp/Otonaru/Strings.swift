import Foundation
import Shared

/// 画面の文言。Android / Desktop の Strings.kt と同じ内容を、設定の言語（日本語・English・中文）で切り替える。
struct Strings {
    let home, downloads, settings, search: String
    let searchPrompt, sort: String
    let browse, circles, tags, randomPlay, filterNames, noWorks: String
    let newest, popular, topRated: String
    let loadFailed, retry: String
    let noDownloads, noDownloadsHint: String
    let notPlaying, openPlayer, playbackPosition: String
    let play, pause, next, previous, nowPlaying: String
    let tracks, playAll, downloadAll, download, downloaded: String
    let downloading: (Int) -> String
    let rewindBy, forwardBy: (Int32) -> String
    let account, login, loginHint, loggedIn, logout, userName, password, cancel: String
    let wrongCredentials, invalidInput: String
    let loginFailed: (Int32) -> String
    let general, language, server, appearance, theme, themeSystem, themeLight, themeDark: String
    let player, forwardSeek, rewindSeek: String
    let seconds: (Int32) -> String
    let streamingQuality, qualityFirst, smoothFirst: String
    let searchSettings, globalFilter, globalFilterHint: String
    let playlists, addToPlaylist, newPlaylist, create, close, previousPage, nextPage: String
    let worksCount: (Int32) -> String
    let loginRequired, loginRequiredHint, noPlaylists, likedPlaylist, markedPlaylist: String
    let select: String
    let selectedCount: (Int) -> String
    let addedToPlaylist: (Int, String) -> String
    let listView, cardView: String
    let workDetails, workNumber, circle, voiceActors, releaseDate, addedDate, durationLabel, priceLabel, sales, ratingLabel, reviewCount, ageRating, ageGeneral, ageR15, ageAdult, subtitles, otherLanguages, openDlsite: String
    let tag: String
    let subtitleLabel, yes, no: String
    let parentFolder: String
    let progress, history, progressMarked, progressListening, progressListened, progressReplay, progressPostponed: String
    let progressLoadFailed: String
    let delete, deleteDownloadConfirm, deleteWorkConfirm, deleteFailed: String
    let requestFailed: String
    let sleepTimer, sleepOff, sleepEndOfTrack: String
    let openWork: String
    let thisDevice: String
    let invalidUrl: String
    let otherLocalServer: String
    let noLocalServer: String
    let localServerHint: String
    let localServer: String
    let downloadStarted: String
    let downloadToServer, serverDownloadStarted, serverDownloadUnsupported: String
    let searchInPlaylist: String
    let more: String
    let save: String
    let deletePlaylistConfirm: String
    let rename: String
    let sleepMinutes: (Int) -> String
    let sessionExpired: String

    static let ja = Strings(
        home: "ホーム", downloads: "ダウンロード", settings: "設定", search: "検索",
        searchPrompt: "タイトル・サークル・声優・タグ", sort: "並び順",
        browse: "探す", circles: "サークル", tags: "タグ", randomPlay: "ランダム再生", filterNames: "名前で絞り込む", noWorks: "作品が見つかりません",
        newest: "新着", popular: "人気", topRated: "高評価",
        loadFailed: "読み込めませんでした", retry: "再試行",
        noDownloads: "ダウンロードした作品はありません", noDownloadsHint: "作品ページのダウンロードボタンから保存できます",
        notPlaying: "再生していません", openPlayer: "再生画面を開く", playbackPosition: "再生位置",
        play: "再生", pause: "一時停止", next: "次へ", previous: "前へ", nowPlaying: "再生中",
        tracks: "トラック", playAll: "すべて再生", downloadAll: "すべてダウンロード", download: "ダウンロード", downloaded: "ダウンロード済み",
        downloading: { "ダウンロード中 \($0)%" },
        rewindBy: { "\($0)秒戻る" }, forwardBy: { "\($0)秒進む" },
        account: "アカウント", login: "ログイン", loginHint: "asmr.one のアカウントでログイン", loggedIn: "ログイン中",
        logout: "ログアウト", userName: "ユーザー名", password: "パスワード", cancel: "キャンセル",
        wrongCredentials: "ユーザー名またはパスワードが違います", invalidInput: "ユーザー名とパスワードは 5 文字以上で入力してください",
        loginFailed: { "ログインできませんでした（\($0)）" },
        general: "一般", language: "言語", server: "サーバー", appearance: "外観", theme: "テーマ",
        themeSystem: "システム", themeLight: "ライト", themeDark: "ダーク",
        player: "プレイヤー", forwardSeek: "早送りの秒数", rewindSeek: "巻き戻しの秒数",
        seconds: { "\($0) 秒" },
        streamingQuality: "ストリーミング品質", qualityFirst: "音質優先", smoothFirst: "なめらかさ優先",
        searchSettings: "検索", globalFilter: "グローバルフィルター",
        globalFilterHint: "一覧と検索に常にかける条件。検索キーワードと同じ書き方です（例: $-tag:タグ名$ で除外、$age:general$ で全年齢のみ）",
        playlists: "プレイリスト", addToPlaylist: "プレイリストに追加", newPlaylist: "新しいプレイリスト", create: "作成", close: "閉じる", previousPage: "前のページ", nextPage: "次のページ",
        worksCount: { "\($0) 作品" },
        loginRequired: "プレイリストを使うにはログインしてください",
        loginRequiredHint: "設定のアカウントからログインできます。プレイリストは asmr.one と同期されます",
        noPlaylists: "プレイリストはありません", likedPlaylist: "お気に入り", markedPlaylist: "マーク済み",
        select: "選択", selectedCount: { "\($0) 件を選択" }, addedToPlaylist: { "「\($1)」に \($0) 件を追加しました" },
        listView: "リスト表示", cardView: "カード表示",
        workDetails: "作品詳細", workNumber: "作品番号", circle: "サークル", voiceActors: "声優", releaseDate: "発売日", addedDate: "登録日", durationLabel: "再生時間", priceLabel: "価格", sales: "販売数", ratingLabel: "評価", reviewCount: "コメント数", ageRating: "年齢指定", ageGeneral: "全年齢", ageR15: "R-15", ageAdult: "R-18", subtitles: "字幕あり", otherLanguages: "他の言語版", openDlsite: "DLsite で見る",
        tag: "タグ",
        subtitleLabel: "字幕", yes: "あり", no: "なし",
        parentFolder: "上のフォルダーへ",
        progress: "視聴進捗", history: "履歴", progressMarked: "聴きたい", progressListening: "視聴中", progressListened: "視聴済み", progressReplay: "もう一度", progressPostponed: "後で聴く",
        progressLoadFailed: "視聴進捗を読み込めませんでした。もう一度押すと読み直します",
        delete: "削除", deleteDownloadConfirm: "このファイルを端末から削除しますか？", deleteWorkConfirm: "この作品のダウンロード済みファイルをすべて削除しますか？", deleteFailed: "削除できませんでした。再生中のファイルは消せないことがあります",
        requestFailed: "通信に失敗しました",
        sleepTimer: "スリープタイマー", sleepOff: "オフ", sleepEndOfTrack: "この曲の終わりまで",
        openWork: "作品ページへ",
        thisDevice: "この端末",
        invalidUrl: "URL の形が正しくありません",
        otherLocalServer: "いま設定しているローカルサーバーの作品ではありません",
        noLocalServer: "ローカルサーバーが設定されていません",
        localServerHint: "asmr.one と同じ形の API を持つ手元のサーバー（Kikoeru など）の URL。設定すると、その作品がダウンロードに並びます（例: http://192.168.1.10:8888）",
        localServer: "ローカルサーバー",
        downloadStarted: "ダウンロードを始めました",
        downloadToServer: "ローカルサーバーにダウンロード",
        serverDownloadStarted: "ローカルサーバーがダウンロードを始めました。終わってからサーバーでスキャンすると一覧に出ます",
        serverDownloadUnsupported: "このローカルサーバーは、サーバーへのダウンロードに対応していません",
        searchInPlaylist: "プレイリスト内を検索",
        more: "その他",
        save: "保存",
        deletePlaylistConfirm: "このプレイリストを asmr.one から削除しますか？元に戻せません",
        rename: "名前を変更",
        sleepMinutes: { "\($0) 分" },
        sessionExpired: "ログインの有効期限が切れました。もう一度ログインしてください"
    )

    static let en = Strings(
        home: "Home", downloads: "Downloads", settings: "Settings", search: "Search",
        searchPrompt: "Title, circle, voice actor, tag", sort: "Sort",
        browse: "Browse", circles: "Circles", tags: "Tags", randomPlay: "Random play", filterNames: "Filter by name", noWorks: "No works found",
        newest: "Newest", popular: "Popular", topRated: "Top rated",
        loadFailed: "Couldn't load", retry: "Retry",
        noDownloads: "No downloaded works", noDownloadsHint: "Use the download button on a work page to save it",
        notPlaying: "Not playing", openPlayer: "Open player", playbackPosition: "Playback position",
        play: "Play", pause: "Pause", next: "Next", previous: "Previous", nowPlaying: "Now playing",
        tracks: "Tracks", playAll: "Play all", downloadAll: "Download all", download: "Download", downloaded: "Downloaded",
        downloading: { "Downloading \($0)%" },
        rewindBy: { "Back \($0) seconds" }, forwardBy: { "Forward \($0) seconds" },
        account: "Account", login: "Log in", loginHint: "Log in with your asmr.one account", loggedIn: "Logged in",
        logout: "Log out", userName: "Username", password: "Password", cancel: "Cancel",
        wrongCredentials: "Incorrect username or password", invalidInput: "Username and password must be at least 5 characters",
        loginFailed: { "Couldn't log in (\($0))" },
        general: "General", language: "Language", server: "Server", appearance: "Appearance", theme: "Theme",
        themeSystem: "System", themeLight: "Light", themeDark: "Dark",
        player: "Player", forwardSeek: "Forward seek time", rewindSeek: "Rewind seek time",
        seconds: { "\($0) seconds" },
        streamingQuality: "Streaming quality", qualityFirst: "Quality first", smoothFirst: "Smooth first",
        searchSettings: "Search", globalFilter: "Global filter",
        globalFilterHint: "Always applied to lists and searches. Same syntax as search keywords (e.g. $-tag:name$ to exclude, $age:general$ for all ages only)",
        playlists: "Playlists", addToPlaylist: "Add to playlist", newPlaylist: "New playlist", create: "Create", close: "Close", previousPage: "Previous page", nextPage: "Next page",
        worksCount: { $0 == 1 ? "1 work" : "\($0) works" },
        loginRequired: "Log in to use playlists",
        loginRequiredHint: "Log in from Account in Settings. Playlists are synced with asmr.one",
        noPlaylists: "No playlists", likedPlaylist: "Liked", markedPlaylist: "Marked",
        select: "Select", selectedCount: { "\($0) selected" }, addedToPlaylist: { "Added \($0) to “\($1)”" },
        listView: "List view", cardView: "Card view",
        workDetails: "Work details", workNumber: "Work ID", circle: "Circle", voiceActors: "Voice actors", releaseDate: "Release date", addedDate: "Added", durationLabel: "Duration", priceLabel: "Price", sales: "Sales", ratingLabel: "Rating", reviewCount: "Comments", ageRating: "Age rating", ageGeneral: "All ages", ageR15: "R-15", ageAdult: "R-18", subtitles: "Subtitles", otherLanguages: "Other languages", openDlsite: "Open on DLsite",
        tag: "Tag",
        subtitleLabel: "Subtitles", yes: "Yes", no: "No",
        parentFolder: "Up one folder",
        progress: "Progress", history: "History", progressMarked: "Want to listen", progressListening: "Listening", progressListened: "Listened", progressReplay: "Replay", progressPostponed: "Postponed",
        progressLoadFailed: "Could not load the progress. Tap again to retry",
        delete: "Delete", deleteDownloadConfirm: "Delete this file from this device?", deleteWorkConfirm: "Delete all downloaded files of this work?", deleteFailed: "Couldn't delete. A file that is playing may not be deletable.",
        requestFailed: "Request failed",
        sleepTimer: "Sleep timer", sleepOff: "Off", sleepEndOfTrack: "End of track",
        openWork: "Go to work",
        thisDevice: "This device",
        invalidUrl: "This URL is not valid",
        otherLocalServer: "This work is not from the local server that is currently set",
        noLocalServer: "No local server is set",
        localServerHint: "URL of your own server with the same API as asmr.one, such as Kikoeru. Once set, its works appear in Downloads (e.g. http://192.168.1.10:8888)",
        localServer: "Local server",
        downloadStarted: "Download started",
        downloadToServer: "Download to local server",
        serverDownloadStarted: "The local server started downloading. Scan on the server when it finishes to list the work",
        serverDownloadUnsupported: "This local server does not support downloading to it",
        searchInPlaylist: "Search this playlist",
        more: "More",
        save: "Save",
        deletePlaylistConfirm: "Delete this playlist from asmr.one? This cannot be undone.",
        rename: "Rename",
        sleepMinutes: { "\($0) min" },
        sessionExpired: "Your login has expired. Please log in again."
    )

    static let zh = Strings(
        home: "首页", downloads: "下载", settings: "设置", search: "搜索",
        searchPrompt: "标题、社团、声优、标签", sort: "排序",
        browse: "发现", circles: "社团", tags: "标签", randomPlay: "随心听", filterNames: "按名称筛选", noWorks: "没有找到作品",
        newest: "最新", popular: "热门", topRated: "高评分",
        loadFailed: "加载失败", retry: "重试",
        noDownloads: "没有已下载的作品", noDownloadsHint: "可在作品页面点击下载按钮保存",
        notPlaying: "未在播放", openPlayer: "打开播放器", playbackPosition: "播放进度",
        play: "播放", pause: "暂停", next: "下一首", previous: "上一首", nowPlaying: "正在播放",
        tracks: "音轨", playAll: "全部播放", downloadAll: "全部下载", download: "下载", downloaded: "已下载",
        downloading: { "下载中 \($0)%" },
        rewindBy: { "后退 \($0) 秒" }, forwardBy: { "快进 \($0) 秒" },
        account: "账户", login: "登录", loginHint: "使用 asmr.one 账户登录", loggedIn: "已登录",
        logout: "退出登录", userName: "用户名", password: "密码", cancel: "取消",
        wrongCredentials: "用户名或密码错误", invalidInput: "用户名和密码至少需要 5 个字符",
        loginFailed: { "登录失败（\($0)）" },
        general: "通用", language: "语言", server: "服务器", appearance: "外观", theme: "主题",
        themeSystem: "跟随系统", themeLight: "浅色", themeDark: "深色",
        player: "播放器", forwardSeek: "快进时间", rewindSeek: "后退时间",
        seconds: { "\($0) 秒" },
        streamingQuality: "串流音质", qualityFirst: "音质优先", smoothFirst: "流畅优先",
        searchSettings: "搜索", globalFilter: "全局筛选",
        globalFilterHint: "始终应用于列表和搜索，语法与搜索关键字相同（例：$-tag:标签名$ 排除，$age:general$ 仅全年龄）",
        playlists: "播放列表", addToPlaylist: "添加到播放列表", newPlaylist: "新建播放列表", create: "创建", close: "关闭", previousPage: "上一页", nextPage: "下一页",
        worksCount: { "\($0) 部作品" },
        loginRequired: "登录后即可使用播放列表",
        loginRequiredHint: "可在设置的账户中登录。播放列表与 asmr.one 同步",
        noPlaylists: "没有播放列表", likedPlaylist: "我喜欢的", markedPlaylist: "我标记的",
        select: "选择", selectedCount: { "已选择 \($0) 项" }, addedToPlaylist: { "已将 \($0) 项添加到「\($1)」" },
        listView: "列表视图", cardView: "卡片视图",
        workDetails: "作品详情", workNumber: "作品编号", circle: "社团", voiceActors: "声优", releaseDate: "发售日", addedDate: "收录日", durationLabel: "时长", priceLabel: "价格", sales: "售出", ratingLabel: "评分", reviewCount: "评论数", ageRating: "年龄分级", ageGeneral: "全年龄", ageR15: "R-15", ageAdult: "R-18", subtitles: "带字幕", otherLanguages: "其他语言版本", openDlsite: "在 DLsite 查看",
        tag: "标签",
        subtitleLabel: "字幕", yes: "有", no: "无",
        parentFolder: "返回上一级",
        progress: "收听进度", history: "历史", progressMarked: "想听", progressListening: "在听", progressListened: "听过", progressReplay: "重听", progressPostponed: "搁置",
        progressLoadFailed: "无法读取收听进度。再次点击可重试",
        delete: "删除", deleteDownloadConfirm: "要从此设备删除此文件吗？", deleteWorkConfirm: "要删除此作品的所有已下载文件吗？", deleteFailed: "无法删除。正在播放的文件可能无法删除。",
        requestFailed: "请求失败",
        sleepTimer: "睡眠定时", sleepOff: "关闭", sleepEndOfTrack: "播放完本曲",
        openWork: "查看作品",
        thisDevice: "此设备",
        invalidUrl: "URL 格式不正确",
        otherLocalServer: "此作品不属于当前设置的本地服务器",
        noLocalServer: "未设置本地服务器",
        localServerHint: "与 asmr.one 使用相同 API 的自建服务器（如 Kikoeru）的 URL。设置后，其作品会显示在下载中（例：http://192.168.1.10:8888）",
        localServer: "本地服务器",
        downloadStarted: "已开始下载",
        downloadToServer: "下载到本地服务器",
        serverDownloadStarted: "本地服务器已开始下载。完成后在服务器上扫描，作品就会出现在列表中",
        serverDownloadUnsupported: "此本地服务器不支持下载到服务器",
        searchInPlaylist: "在播放列表中搜索",
        more: "更多",
        save: "保存",
        deletePlaylistConfirm: "要从 asmr.one 删除此播放列表吗？此操作无法撤销。",
        rename: "重命名",
        sleepMinutes: { "\($0) 分钟" },
        sessionExpired: "登录已过期，请重新登录"
    )

    static func of(_ language: Language) -> Strings {
        switch language {
        case .en: .en
        case .zh: .zh
        default: .ja
        }
    }

    func label(_ order: Order) -> String {
        switch order {
        case .popular: popular
        case .rating: topRated
        default: newest
        }
    }

    /// 一覧の名前
    func label(_ kind: SuggestionKind) -> String {
        switch kind {
        case .circle: circles
        case .va: voiceActors
        default: tags
        }
    }

    func label(_ progress: ListenProgress) -> String {
        switch progress {
        case .marked: progressMarked
        case .listening: progressListening
        case .listened: progressListened
        case .replay: progressReplay
        default: progressPostponed
        }
    }

    func label(_ theme: ThemeMode) -> String {
        switch theme {
        case .light: themeLight
        case .dark: themeDark
        default: themeSystem
        }
    }

    func age(_ category: String) -> String? {
        switch category {
        case "general": ageGeneral
        case "r15": ageR15
        case "adult": ageAdult
        default: nil
        }
    }

    func label(_ quality: StreamQuality) -> String {
        quality == .quality ? qualityFirst : smoothFirst
    }

    /// サイトが自動で作るプレイリストは名前が内部キーなので訳して出す。
    func name(_ playlist: Playlist) -> String {
        switch playlist.name {
        case Playlist.companion.LIKED: likedPlaylist
        case Playlist.companion.MARKED: markedPlaylist
        default: String(playlist.name.trimmingPrefix(Playlist.companion.SYSTEM_PREFIX))
        }
    }

    func loginError(_ error: Error) -> String {
        guard let e = (error as NSError).userInfo["KotlinException"] as? LoginException else { return error.localizedDescription }
        switch e.reason {
        case .wrongCredentials: return wrongCredentials
        case .invalidInput: return invalidInput
        default: return loginFailed(e.status)
        }
    }
}
