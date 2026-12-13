import Shared
import SwiftUI

struct BrowseView: View {
    @Environment(AppModel.self) private var app
    @State private var order = Order.newest

    var body: some View {
        WorkGrid { [order] page in try await app.library.works(page: page, order: order, keyword: nil) }
            // 並び順かグローバルフィルターが変わったら一覧を作り直す
            .id("\(order.name)|\(app.settings.globalFilter)")
            .navigationTitle("otonaru")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Picker(app.strings.sort, selection: $order) {
                            ForEach(Order.all, id: \.self) { Text(app.strings.label($0)).tag($0) }
                        }
                    } label: {
                        Label(app.strings.sort, systemImage: "arrow.up.arrow.down")
                    }
                }
            }
    }
}

struct SearchView: View {
    @Environment(AppModel.self) private var app
    @State private var text = ""
    @State private var submitted = ""
    /// プレイリストにまとめて追加する作品（選んだ順）。nil は選んでいないとき。検索し直しても残す
    @State private var selection: [Work]?
    @State private var showsPicker = false
    @State private var suggestions: [Suggestion] = []

    var body: some View {
        Group {
            if submitted.isEmpty {
                ContentUnavailableView(
                    app.strings.searchWorks,
                    systemImage: "magnifyingglass",
                    description: Text(app.strings.searchHint)
                )
            } else {
                // ログイン中だけ、選んでプレイリストにまとめて追加できる
                WorkGrid(selection: app.settings.userName == nil ? nil : $selection) { [submitted] page in
                    try await app.library.works(page: page, order: .newest, keyword: submitted)
                }
                .id("\(submitted)|\(app.settings.globalFilter)")
            }
        }
        .navigationTitle(selection.map { app.strings.selectedCount($0.count) } ?? app.strings.search)
        .searchable(text: $text, prompt: app.strings.searchPrompt)
        // 候補を選ぶと欄の中身がその検索条件に置き換わる（検索はキーボードの検索で）
        .searchSuggestions {
            ForEach(suggestions, id: \.text) { SuggestionLabel(suggestion: $0).searchCompletion($0.text) }
        }
        .task(id: text) { suggestions = await app.suggestions(for: text) }
        .onSubmit(of: .search) { submitted = text.trimmingCharacters(in: .whitespaces) }
        .toolbar {
            if app.settings.userName != nil, !submitted.isEmpty {
                if let selection {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(app.strings.cancel) { self.selection = nil }
                    }
                    ToolbarItem(placement: .primaryAction) {
                        Button(app.strings.addToPlaylist, systemImage: "text.badge.plus") { showsPicker = true }
                            .disabled(selection.isEmpty)
                    }
                } else {
                    ToolbarItem(placement: .primaryAction) {
                        Button(app.strings.select) { selection = [] }
                    }
                }
            }
        }
        .sheet(isPresented: $showsPicker) {
            AddToPlaylistSheet(works: selection ?? []) { playlist, count in
                selection = nil
                app.show(app.strings.addedToPlaylist(count, app.strings.name(playlist)), symbol: "checkmark.circle")
            }
        }
        .onChange(of: app.settings.userName) { if $1 == nil { selection = nil } }
    }
}

/// 検索欄・フィルター欄の候補 1 件（種類のアイコン・名前・作品数）。
struct SuggestionLabel: View {
    let suggestion: Suggestion
    @Environment(AppModel.self) private var app

    var body: some View {
        Label {
            VStack(alignment: .leading) {
                Text(suggestion.label).lineLimit(1)
                Text(app.strings.worksCount(suggestion.count)).font(.caption).foregroundStyle(.secondary)
            }
        } icon: {
            switch suggestion.kind {
            case .circle: Image(systemName: "person.3").accessibilityLabel(app.strings.circle)
            case .va: Image(systemName: "mic").accessibilityLabel(app.strings.voiceActors)
            default: Image(systemName: "tag").accessibilityLabel(app.strings.tag)
            }
        }
    }
}

/// タグ・CV・サークルから開く検索。title は画面上部の表示、keyword はサイトの検索構文。
struct SearchQuery: Hashable {
    let title: String
    let keyword: String
}

struct SearchResultsView: View {
    let query: SearchQuery
    @Environment(AppModel.self) private var app
    @State private var order = Order.newest

    var body: some View {
        WorkGrid { [order, keyword = query.keyword] page in try await app.library.works(page: page, order: order, keyword: keyword) }
            .id("\(order.name)|\(app.settings.globalFilter)")
            .navigationTitle(query.title)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Picker(app.strings.sort, selection: $order) {
                            ForEach(Order.all, id: \.self) { Text(app.strings.label($0)).tag($0) }
                        }
                    } label: {
                        Label(app.strings.sort, systemImage: "arrow.up.arrow.down")
                    }
                }
            }
    }
}

/// 無限スクロールする作品グリッド。最後のカードが表示されたら次のページを読む。
/// ホーム・検索・プレイリストの中身で共用し、取得方法だけ [fetch] で差し替える。
struct WorkGrid: View {
    /// 選んでいる間（中身が nil でない）は、カードを押すと開かずに選ぶ。長押しのメニューからも選び始められる
    var selection: Binding<[Work]?>? = nil
    let fetch: (Int32) async throws -> WorksPage

    @Environment(AppModel.self) private var app
    @State private var works: [Work] = []
    @State private var seen: Set<Int32> = []
    @State private var page: Int32 = 0
    @State private var hasNext = true
    @State private var isLoading = false
    @State private var error: String?

    var body: some View {
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 160), spacing: 16)], spacing: 20) {
                ForEach(works) { work in
                    Group {
                        if let selected = selection?.wrappedValue {
                            Button { toggle(work) } label: {
                                WorkCard(work: work, selected: selected.contains { $0.id == work.id })
                            }
                        } else {
                            NavigationLink(value: work) { WorkCard(work: work) }
                                .contextMenu {
                                    if selection != nil {
                                        Button(app.strings.select, systemImage: "checkmark.circle") { toggle(work) }
                                    }
                                }
                        }
                    }
                    .buttonStyle(.plain)
                    // LazyVGrid の中なので、実際にスクロールして近づいたときだけ走る
                    .task { if work == works.last { await loadMore() } }
                }
            }
            .padding(.horizontal)
            footer.padding()
        }
        .task { if works.isEmpty { await loadMore() } }
        .refreshable { await reload() }
        .navigationDestination(for: Work.self) { WorkView(work: $0) }
    }

    @ViewBuilder private var footer: some View {
        if let error {
            ContentUnavailableView {
                Label(app.strings.loadFailed, systemImage: "wifi.exclamationmark")
            } description: {
                Text(error)
            } actions: {
                Button(app.strings.retry) { Task { await loadMore() } }
            }
        } else if hasNext {
            ProgressView()
        } else if works.isEmpty {
            ContentUnavailableView.search
        }
    }

    /// 選んでいなければ、この作品を選んで選び始める
    private func toggle(_ work: Work) {
        let current = selection?.wrappedValue ?? []
        selection?.wrappedValue = current.contains { $0.id == work.id } ? current.filter { $0.id != work.id } : current + [work]
    }

    private func reload() async {
        works = []
        seen = []
        page = 0
        hasNext = true
        error = nil
        await loadMore()
    }

    private func loadMore() async {
        guard !isLoading, hasNext else { return }
        isLoading = true
        defer { isLoading = false }
        do {
            // 新着が増えるとページ境界がずれて重複するので弾き、全部重複なら次のページへ進む
            var added = 0
            repeat {
                let result = try await fetch(page + 1)
                let fresh = result.works.filter { seen.insert($0.id).inserted }
                works += fresh
                added = fresh.count
                page = result.pagination.currentPage
                hasNext = result.pagination.hasNext
            } while added == 0 && hasNext
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
    }
}

struct WorkCard: View {
    let work: Work
    /// 選んでいる間だけ true / false で、右上に印を出す（nil は選んでいないとき）
    var selected: Bool? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Cover(url: work.mainCoverUrl)
                .clipShape(.rect(cornerRadius: 16))
                .overlay(alignment: .topTrailing) {
                    if let selected {
                        Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                            .font(.title2)
                            .foregroundStyle(selected ? Palette.primary : .secondary)
                            .background(Circle().fill(.background))
                            .padding(8)
                    }
                }
            Text(work.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(2)
                .multilineTextAlignment(.leading)
            Text(work.name)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
            if work.rating > 0 {
                Label(work.rating.formatted(.number.precision(.fractionLength(2))), systemImage: "star.fill")
                    .font(.caption2)
                    .foregroundStyle(Palette.tertiary)
            }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(selected == true ? .isSelected : [])
    }
}

/// 4:3 のカバー画像。読み込み中は MD3 の surfaceContainer で埋める。
/// AsyncImage はスクロールで作り直されるたびに読み直して一瞬空になるので、表示した画像はメモリに残しておく。
struct Cover: View {
    let url: String
    @State private var loaded: UIImage?

    var body: some View {
        Palette.surfaceContainer
            .aspectRatio(4 / 3, contentMode: .fit)
            .overlay {
                if let image = loaded ?? CoverCache.images.object(forKey: url as NSString) {
                    Image(uiImage: image).resizable().scaledToFill()
                }
            }
            .clipped()
            .accessibilityHidden(true)
            .task(id: url) {
                // キャッシュにあっても手元に持つ（表示中に NSCache から捨てられても消えないように）
                loaded = CoverCache.images.object(forKey: url as NSString)
                guard loaded == nil,
                      let source = URL(string: url),
                      let response = try? await URLSession.shared.data(from: source), // 元のデータは URLCache にも残る
                      let image = await UIImage(data: response.0)?.byPreparingForDisplay() // 展開はメインスレッドの外で
                else { return }
                CoverCache.images.setObject(image, forKey: url as NSString, cost: image.cgImage.map { $0.bytesPerRow * $0.height } ?? response.0.count)
                loaded = image
            }
    }
}

private enum CoverCache {
    /// 展開した大きさで 64MB まで。超えたりメモリが足りなくなったりしたら捨てる（URLCache から読み直せる）
    static let images: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.totalCostLimit = 64 << 20
        return cache
    }()
}
