import Shared
import SwiftUI

struct BrowseView: View {
    @Environment(AppModel.self) private var app
    @State private var order = Order.newest
    @State private var selection: [Work]?

    var body: some View {
        WorkGrid(selection: $selection) { [order] page in try await app.library.works(page: page, order: order, keyword: nil) }
            // 並び順かグローバルフィルターが変わったら一覧を作り直す
            .id("\(order.name)|\(app.settings.globalFilter)")
            .selectsWorks($selection, title: "otonaru")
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
    @Environment(\.push) private var push
    @State private var text = ""
    @State private var submitted = ""
    /// 検索し直しても残し、別の検索結果からも足せる
    @State private var selection: [Work]?
    @State private var suggestions: [Suggestion] = []

    var body: some View {
        Group {
            if submitted.isEmpty {
                // サイトのサイドバーにある、サークル・タグ・声優の一覧とランダム再生
                List {
                    ForEach(SuggestionKind.all, id: \.self) { kind in
                        NavigationLink(value: kind) { Label(app.strings.label(kind), systemImage: kind.symbol) }
                    }
                    Button { app.openRandom { push($0) } } label: {
                        HStack {
                            Label(app.strings.randomPlay, systemImage: "shuffle")
                            Spacer()
                            if app.isPickingRandom { ProgressView() }
                        }
                    }
                    .disabled(app.isPickingRandom)
                }
            } else {
                WorkGrid(selection: $selection) { [submitted] page in
                    try await app.library.works(page: page, order: .newest, keyword: submitted)
                }
                .id("\(submitted)|\(app.settings.globalFilter)")
            }
        }
        .selectsWorks($selection, title: app.strings.search, enabled: !submitted.isEmpty)
        .searchable(text: $text, prompt: app.strings.searchPrompt)
        // iPhone では検索している間、題名と「選択」などのボタンが隠れ、検索を終えると結果も消えるので選べない
        .searchPresentationToolbarBehavior(.avoidHidingContent)
        // 候補を選ぶと欄の中身がその検索条件に置き換わる（検索はキーボードの検索で）
        .searchSuggestions {
            ForEach(suggestions, id: \.text) { SuggestionLabel(suggestion: $0).searchCompletion($0.text) }
        }
        .task(id: text) {
            let found = await app.suggestions(for: text)
            // 検索した後に届いた候補を出すと、結果に重なる
            suggestions = text.trimmingCharacters(in: .whitespaces) == submitted ? [] : found
        }
        .onSubmit(of: .search) {
            submitted = text.trimmingCharacters(in: .whitespaces)
            suggestions = []
        }
        // 検索をやめたら（欄を空にしたら）、検索する前の画面に戻す
        .onChange(of: text) { if $1.isEmpty { submitted = "" } }
    }
}

/// 一覧から作品を選んでプレイリストにまとめて追加する、画面の上のボタンと追加先のシート（ログイン中だけ）。
/// 選んでいる間は、題名の代わりに選んだ件数を出す。
private struct WorkSelection: ViewModifier {
    /// 選んだ作品（選んだ順）。nil は選んでいないとき
    @Binding var selection: [Work]?
    let title: String
    let enabled: Bool
    @Environment(AppModel.self) private var app
    @State private var showsPicker = false

    func body(content: Content) -> some View {
        content
            .navigationTitle((enabled ? selection : nil).map { app.strings.selectedCount($0.count) } ?? title)
            .toolbar {
                if app.settings.userName != nil, enabled {
                    if let selection {
                        ToolbarItem(placement: .primaryAction) {
                            Button(app.strings.addToPlaylist, systemImage: "text.badge.plus") { showsPicker = true }
                                .disabled(selection.isEmpty)
                        }
                        ToolbarItem(placement: .primaryAction) {
                            Button(app.strings.cancel) { self.selection = nil }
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

extension View {
    /// 画面の題名を付け、作品を選んでプレイリストにまとめて追加できるようにする
    func selectsWorks(_ selection: Binding<[Work]?>, title: String, enabled: Bool = true) -> some View {
        modifier(WorkSelection(selection: selection, title: title, enabled: enabled))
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
            let image = Image(systemName: suggestion.kind.symbol)
            switch suggestion.kind {
            case .circle: image.accessibilityLabel(app.strings.circle)
            case .va: image.accessibilityLabel(app.strings.voiceActors)
            default: image.accessibilityLabel(app.strings.tag)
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
    @State private var selection: [Work]?

    var body: some View {
        WorkGrid(selection: $selection) { [order, keyword = query.keyword] page in
            try await app.library.works(page: page, order: order, keyword: keyword)
        }
            .id("\(order.name)|\(app.settings.globalFilter)")
            .selectsWorks($selection, title: query.title)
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
    /// 選んでいる間（nil でない）は、カードを押すと開かずに選ぶ。長押しのメニューからも選び始められる
    @Binding var selection: [Work]?
    /// asmr.one のプレイリストに入れられない一覧（ローカルサーバー）では false
    var playlists = true
    let fetch: (Int32) async throws -> WorksPage

    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player
    /// プレイリストの追加先を選んでいる作品
    @State private var adding: Work?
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
                        if let selected = selection {
                            Button { toggle(work) } label: {
                                WorkCard(work: work, selected: selected.contains { $0.id == work.id })
                            }
                        } else {
                            NavigationLink(value: work) { WorkCard(work: work) }
                                .contextMenu { quickActions(work) }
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
        .task(id: app.settings.localServer) { await app.checkDownloadServer() }
        .refreshable { await reload() }
        .sheet(item: $adding) { PlaylistPickerSheet(work: $0) }
    }

    /// カードの長押し（iPad・Mac では右クリックも）で出すメニュー
    @ViewBuilder private func quickActions(_ work: Work) -> some View {
        Button(app.strings.play, systemImage: "play.fill") { play(work) }
        Button(app.strings.downloadAll, systemImage: "arrow.down.circle") { download(work) }
        if app.canDownloadToServer(work) {
            Button(app.strings.downloadToServer, systemImage: "server.rack") { app.downloadToServer(work) }
        }
        if playlists, app.settings.userName != nil {
            Button(app.strings.addToPlaylist, systemImage: "text.badge.plus") { adding = work }
            Button(app.strings.select, systemImage: "checkmark.circle") { toggle(work) }
        }
    }

    /// 失敗はバナーで知らせる（Library.failures）
    private func play(_ work: Work) {
        app.quickPlay?.cancel()
        app.quickPlay = Task {
            guard let tracks = try? await app.library.tracks(work: work, toastLocalServer: true), !Task.isCancelled else { return }
            app.start(work, tracks, on: player)
        }
    }

    private func download(_ work: Work) {
        Task {
            guard let tracks = try? await app.library.tracks(work: work, toastLocalServer: true), !tracks.isEmpty else { return }
            let done = tracks.allSatisfy { app.library.localPath(work: work, track: $0) != nil }
            if !done { app.library.download(work: work, tracks: tracks) }
            app.show(done ? app.strings.downloaded : app.strings.downloadStarted, symbol: "arrow.down.circle")
        }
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
        let current = selection ?? []
        selection = current.contains { $0.id == work.id } ? current.filter { $0.id != work.id } : current + [work]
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
