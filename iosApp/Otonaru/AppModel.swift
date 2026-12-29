import Observation
import Shared
import SwiftUI

extension Work: @retroactive Identifiable {}
extension Track: @retroactive Identifiable {}
extension Playlist: @retroactive Identifiable {}

extension Order {
    static let all: [Order] = [.newest, .popular, .rating]
}

/// Kotlin の Library と、そのダウンロード進捗を SwiftUI に渡す。
@MainActor @Observable
final class AppModel {
    let library: Library
    /// ダウンロード中のトラック id → 0...1（失敗は -1）
    private(set) var progress: [String: Float] = [:]
    /// 削除のたびに増える。削除は progress を動かさないので、画面はこれも見て読み直す
    private(set) var deletions = 0
    private(set) var settings: Settings
    /// ダウンロードを頼めると分かったローカルサーバーの URL
    private(set) var downloadServer: String?
    /// プレイリストの名前を変えたか消した回数。一覧の画面は裏に残っているので、これを見て読み直す
    var playlistEdits = 0
    /// 数秒だけ出すバナーの文言と SF Symbol（API の失敗と、まとめて追加したなどの知らせ）
    private(set) var failureMessage: String?
    private(set) var failureSymbol = "wifi.exclamationmark"
    /// ランダム再生の作品を選んでいる間（ボタンを押せなくする）
    private(set) var isPickingRandom = false
    /// カードのメニューやランダム再生から始めた再生。トラック一覧が届く前に別の作品を押したら、前のほうは取り消す
    @ObservationIgnored var quickPlay: Task<Void, Never>?
    @ObservationIgnored private var stopWatching: [() -> Void] = []
    @ObservationIgnored private var hideFailure: Task<Void, Never>?

    var strings: Strings { .of(settings.language) }

    /// nil はシステムに従う
    var colorScheme: ColorScheme? {
        switch settings.theme {
        case .light: .light
        case .dark: .dark
        default: nil
        }
    }

    init() {
        // AsyncImage が使う URLCache は既定だと 10MB しかなく、7 日キャッシュしてよいカバー画像をすぐ取り直してしまう
        URLCache.shared = URLCache(memoryCapacity: 64 << 20, diskCapacity: 512 << 20)
        let downloads = URL.documentsDirectory.appending(path: "Downloads", directoryHint: .isDirectory).path(percentEncoded: false)
        // 設定（ログイン情報を含む）はアプリ専用の Application Support に置く。
        // 1.2.0 まではダウンロード先にあったので移す（移せなければ元の場所を使い続ける）
        let config = SettingsMigrationKt.settingsDir(
            legacyDir: downloads,
            preferredDir: URL.applicationSupportDirectory.appending(path: "otonaru", directoryHint: .isDirectory).path(percentEncoded: false)
        )
        library = Library(rootPath: downloads, configDir: config)
        settings = library.settings.value as! Settings
        stopWatching = [
            library.watchProgress { [weak self] map in
                MainActor.assumeIsolated { self?.progress = map.mapValues(\.floatValue) }
            },
            library.watchDeletions { [weak self] count in
                MainActor.assumeIsolated { self?.deletions = count.intValue }
            },
            library.watchSettings { [weak self] settings in
                MainActor.assumeIsolated { self?.settings = settings }
            },
            library.watchDownloadServer { [weak self] server in
                MainActor.assumeIsolated { self?.downloadServer = server }
            },
            library.watchFailures { [weak self] failure in
                MainActor.assumeIsolated { self?.showFailure(failure) }
            },
        ]
        // 起動時にログインがまだ有効か確かめる（期限切れならログアウトし、バナーで知らせる）
        Task { try? await library.checkSession() }
    }

    private func showFailure(_ failure: ApiFailure) {
        if failure.sessionExpired {
            show(strings.sessionExpired, symbol: "person.crop.circle.badge.exclamationmark")
        } else if failure.otherLocalServer {
            show(strings.otherLocalServer, symbol: "exclamationmark.triangle")
        } else if failure.noLocalServer {
            show(strings.noLocalServer, symbol: "exclamationmark.triangle")
        } else {
            let message = failure.status.map { "\(strings.requestFailed) (HTTP \($0.intValue))" } ?? strings.requestFailed
            show(message, symbol: "wifi.exclamationmark")
        }
    }

    /// 検索欄・フィルター欄の候補。入力が止まってから探す（.task(id:) で呼ぶので、打ち続けると前の呼び出しは取り消される）
    func suggestions(for text: String) async -> [Suggestion] {
        guard (try? await Task.sleep(for: .milliseconds(150))) != nil else { return [] }
        return (try? await library.suggestions(text: text)) ?? []
    }

    /// 再生キュー。再生前に作るので、後でダウンロードを消しても流せるよう配信 URL を添える
    func queue(_ work: Work, _ tracks: [Track]) -> [PlayerModel.Item] {
        tracks.compactMap { t in
            let uri = library.playbackUri(work: work, track: t)
            let isLocal = uri.hasPrefix("/")
            let url = isLocal ? URL(fileURLWithPath: uri) : URL(string: uri)
            return url.map {
                PlayerModel.Item(
                    id: t.id, title: t.title, artist: work.name, artworkURL: URL(string: work.mainCoverUrl), url: $0,
                    fallbackURL: isLocal ? URL(string: t.streamUrl) : nil, workKey: work.key
                )
            }
        }
    }

    /// 作品ページの再生と同じく、フォルダーしか無ければ作品全体を流す
    func start(_ work: Work, _ tracks: [Track], on player: PlayerModel) {
        let top = ModelsKt.folder(tracks, path: "").tracks
        let items = queue(work, top.isEmpty ? tracks : top)
        if !items.isEmpty { player.play(items, at: 0) }
    }

    /// 無作為に選んだ作品のページを open で開き、流し始める（サイトの Random Play はページを開くだけ）。失敗はバナーで知らせる（Library.failures）
    func playRandom(on player: PlayerModel, open: @escaping (Work) -> Void) {
        guard !isPickingRandom else { return }
        isPickingRandom = true
        quickPlay?.cancel()
        quickPlay = Task {
            defer { isPickingRandom = false }
            do {
                guard let work = try await library.randomWork() else {
                    show(strings.noWorks, symbol: "magnifyingglass")
                    return
                }
                // 先に取っておくと、作品ページは同じ応答を HTTP キャッシュから読む。取れなければページだけ開き、そこで読み直せる
                let tracks = (try? await library.tracks(work: work, toastLocalServer: true)) ?? []
                guard !Task.isCancelled else { return }
                open(work)
                start(work, tracks, on: player)
            } catch {}
        }
    }

    /// 設定中のローカルサーバーにダウンロードさせられる（asmr.one の）作品か
    func canDownloadToServer(_ work: Work) -> Bool { downloadServer == settings.localServer && !work.local }

    /// 画面を開いたときに呼ぶ。頼めると分かった後は通信しない
    func checkDownloadServer() async { try? await library.checkDownloadServer() }

    /// 失敗はバナーで知らせる（Library.failures）
    func downloadToServer(_ work: Work) {
        Task {
            guard let started = try? await library.downloadToLocalServer(work: work) else { return }
            if started.boolValue {
                show(strings.serverDownloadStarted, symbol: "arrow.down.circle")
            } else {
                show(strings.serverDownloadUnsupported, symbol: "exclamationmark.triangle")
            }
        }
    }

    /// 上にバナーを数秒だけ出す
    func show(_ message: String, symbol: String) {
        failureMessage = message
        failureSymbol = symbol
        AccessibilityNotification.Announcement(message).post()
        hideFailure?.cancel()
        hideFailure = Task {
            try? await Task.sleep(for: .seconds(3))
            if !Task.isCancelled { failureMessage = nil }
        }
    }
}
