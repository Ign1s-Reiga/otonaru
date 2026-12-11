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
    private(set) var settings: Settings
    @ObservationIgnored private var stopWatching: [() -> Void] = []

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
            library.watchSettings { [weak self] settings in
                MainActor.assumeIsolated { self?.settings = settings }
            },
        ]
    }
}
