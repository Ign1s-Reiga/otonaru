import Observation
import Shared
import SwiftUI

extension Work: @retroactive Identifiable {}
extension Track: @retroactive Identifiable {}

extension Order {
    static let all: [Order] = [.newest, .popular, .rating]

    var label: String {
        switch self {
        case .newest: "新着"
        case .popular: "人気"
        case .rating: "高評価"
        default: name
        }
    }
}

/// Kotlin の Library と、そのダウンロード進捗を SwiftUI に渡す。
@MainActor @Observable
final class AppModel {
    let library: Library
    /// ダウンロード中のトラック id → 0...1（失敗は -1）
    private(set) var progress: [String: Float] = [:]
    private(set) var settings: Settings
    @ObservationIgnored private var stopWatching: [() -> Void] = []

    /// nil はシステムに従う
    var colorScheme: ColorScheme? {
        switch settings.theme {
        case .light: .light
        case .dark: .dark
        default: nil
        }
    }

    init() {
        let root = URL.documentsDirectory.appending(path: "Downloads", directoryHint: .isDirectory)
        library = Library(rootPath: root.path(percentEncoded: false))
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
