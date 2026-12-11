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

    var body: some View {
        Group {
            if submitted.isEmpty {
                ContentUnavailableView(
                    app.strings.searchWorks,
                    systemImage: "magnifyingglass",
                    description: Text(app.strings.searchHint)
                )
            } else {
                WorkGrid { [submitted] page in try await app.library.works(page: page, order: .newest, keyword: submitted) }
                    .id("\(submitted)|\(app.settings.globalFilter)")
            }
        }
        .navigationTitle(app.strings.search)
        .searchable(text: $text, prompt: app.strings.searchPrompt)
        .onSubmit(of: .search) { submitted = text.trimmingCharacters(in: .whitespaces) }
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
                    NavigationLink(value: work) { WorkCard(work: work) }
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

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Cover(url: work.mainCoverUrl)
                .clipShape(.rect(cornerRadius: 16))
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
    }
}

/// 4:3 のカバー画像。読み込み中は MD3 の surfaceContainer で埋める。
struct Cover: View {
    let url: String

    var body: some View {
        Palette.surfaceContainer
            .aspectRatio(4 / 3, contentMode: .fit)
            .overlay {
                AsyncImage(url: URL(string: url)) { $0.resizable().scaledToFill() } placeholder: { EmptyView() }
            }
            .clipped()
            .accessibilityHidden(true)
    }
}
