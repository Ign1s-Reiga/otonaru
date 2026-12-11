import Foundation
import Observation
import Shared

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
    @ObservationIgnored private var stopWatching: (() -> KotlinUnit)?

    init() {
        let root = URL.documentsDirectory.appending(path: "Downloads", directoryHint: .isDirectory)
        library = Library(rootPath: root.path(percentEncoded: false))
        stopWatching = library.watchProgress { [weak self] map in
            MainActor.assumeIsolated {
                self?.progress = map.mapValues(\.floatValue)
            }
        }
    }
}
