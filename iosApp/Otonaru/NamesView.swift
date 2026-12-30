import Shared
import SwiftUI

extension SuggestionKind {
    /// サイトのサイドバーと同じ順
    static let all: [SuggestionKind] = [.circle, .tag, .va]

    var symbol: String {
        switch self {
        case .circle: "person.3"
        case .va: "mic"
        default: "tag"
        }
    }
}

/// サークル・タグ・声優の一覧（サイトと同じく作品数の多い順）。検索欄で絞り込め、押すとその作品を探す。
struct NamesView: View {
    let kind: SuggestionKind
    @Environment(AppModel.self) private var app
    @State private var text = ""
    /// nil は読み込み中
    @State private var names: [Suggestion]?
    @State private var error: String?
    @State private var attempt = 0

    var body: some View {
        let s = app.strings
        List(names ?? [], id: \.text) { name in
            NavigationLink(value: SearchQuery(title: title(name), keyword: name.text)) {
                LabeledContent(name.label, value: s.worksCount(name.count))
            }
        }
        .overlay {
            if let names {
                if names.isEmpty { ContentUnavailableView.search(text: text) }
            } else if let error {
                ContentUnavailableView {
                    Label(s.loadFailed, systemImage: "wifi.exclamationmark")
                } description: {
                    Text(error)
                } actions: {
                    Button(s.retry) { attempt += 1 }
                }
            } else {
                ProgressView()
            }
        }
        // 幅を狭めた iPad の「その他」から開くと、任せたままでは欄が出てこない
        .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: s.filterNames)
        .navigationTitle(s.label(kind))
        // タブに残っている間に言語を変えたら、タグ名を読み直す
        .task(id: "\(attempt)|\(app.settings.language.name)|\(text)") { await load() }
    }

    private func load() async {
        // 打つたびに全件を見ないように
        if names != nil { try? await Task.sleep(for: .milliseconds(150)) }
        guard !Task.isCancelled else { return }
        error = nil
        do {
            let result = try await app.library.names(kind: kind, filter: text)
            if !Task.isCancelled { names = result }
        } catch {
            if !Task.isCancelled { self.error = error.localizedDescription }
        }
    }

    /// 作品ページのサークル・CV・タグから開いたときと同じ題名
    private func title(_ name: Suggestion) -> String {
        switch kind {
        case .circle: name.label
        case .va: "CV: \(name.label)"
        default: "#\(name.label)"
        }
    }
}
