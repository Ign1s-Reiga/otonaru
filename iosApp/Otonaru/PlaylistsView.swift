import Shared
import SwiftUI
import UIKit

/// iPhone のタブバーに並びきらない履歴を開く（RootView）
private struct HistoryLink: Hashable {}

/// asmr.one アカウントのプレイリスト一覧。未ログインならログインを促す。
struct PlaylistsView: View {
    private let showsHistory = UIDevice.current.userInterfaceIdiom == .phone
    @Environment(AppModel.self) private var app
    @State private var playlists: [Playlist]?
    @State private var pagination: Pagination?
    @State private var isLoading = false
    /// 始めた読み込みの数。重なったら、後から始めたほうの結果だけを使う
    @State private var loads = 0
    @State private var error: String?
    @State private var showsCreate = false
    @State private var newName = ""
    @State private var loadedFor: String?
    /// 引っ張って更新した回数。そのとき Library が覚えたカバーを捨てるので、画面に残っているカードもこれで取り直す
    @State private var reloads = 0

    var body: some View {
        let s = app.strings
        Group {
            if app.settings.userName == nil {
                ContentUnavailableView(s.loginRequired, systemImage: "person.crop.circle", description: Text(s.loginRequiredHint))
            } else if let playlists {
                Group {
                    if app.settings.playlistCards {
                        ScrollView {
                            historyCard
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 160), spacing: 12)], spacing: 12) {
                                ForEach(playlists) { playlist in
                                    NavigationLink(value: playlist) { PlaylistCard(playlist: playlist, reloads: reloads) }
                                        .buttonStyle(.plain)
                                }
                            }
                            .padding()
                        }
                    } else {
                        List {
                            if showsHistory { NavigationLink(value: HistoryLink()) { historyLabel } }
                            ForEach(playlists) { playlist in
                                NavigationLink(value: playlist) {
                                    Label {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(s.name(playlist))
                                            Text(s.worksCount(playlist.worksCount))
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                    } icon: {
                                        Image(systemName: playlist.symbol).foregroundStyle(Palette.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                .id(pagination?.currentPage) // ページを切り替えたら先頭から見せる
                .safeAreaInset(edge: .top) { pager }
                .overlay {
                    if playlists.isEmpty { ContentUnavailableView(s.noPlaylists, systemImage: "music.note.list") }
                }
                .refreshable { await load(refresh: true) }
            } else {
                Group {
                    if let error {
                        ContentUnavailableView {
                            Label(s.loadFailed, systemImage: "wifi.exclamationmark")
                        } description: {
                            Text(error)
                        } actions: {
                            Button(s.retry) { Task { await load() } }
                        }
                    } else {
                        ProgressView()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                // 履歴は別の要求なので、プレイリストが読めなくても開けるようにする
                .safeAreaInset(edge: .top) { historyCard }
            }
        }
        .navigationTitle(s.playlists)
        .navigationDestination(for: Playlist.self) { PlaylistView(playlist: $0) }
        .navigationDestination(for: HistoryLink.self) { _ in HistoryView() }
        .toolbar {
            if app.settings.userName != nil {
                // リスト表示とカード表示の切り替え（設定に保存し、次に開いたときも同じ表示にする）
                ToolbarItem(placement: .primaryAction) {
                    let cards = app.settings.playlistCards
                    Button(cards ? s.listView : s.cardView, systemImage: cards ? "list.bullet" : "square.grid.2x2") {
                        app.library.setPlaylistCards(cards: !cards)
                    }
                }
                ToolbarItem(placement: .primaryAction) {
                    Button(s.newPlaylist, systemImage: "plus") {
                        newName = ""
                        showsCreate = true
                    }
                }
            }
        }
        .alert(s.newPlaylist, isPresented: $showsCreate) {
            TextField(s.newPlaylist, text: $newName)
            Button(s.cancel, role: .cancel) {}
            Button(s.create) { Task { await create() } }
                .disabled(newName.trimmingCharacters(in: .whitespaces).isEmpty)
        }
        // 読み込むのは初回とログインし直したときだけ（画面に戻るたびには取り直さない。最新にするには引っ張って更新）
        .task(id: app.settings.userName) {
            guard let user = app.settings.userName, loadedFor != user else { return }
            await load()
            // 失敗したときと、読み終わる前に履歴などを開いて取り消されたときは覚えず、次に開いたときにもう一度読み込む
            if error == nil, !Task.isCancelled { loadedFor = user }
        }
        .onChange(of: app.playlistEdits) { Task { await load(page: pagination?.currentPage ?? 1) } }
    }

    @ViewBuilder private var historyCard: some View {
        if showsHistory {
            NavigationLink(value: HistoryLink()) {
                HStack {
                    historyLabel
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
                .padding()
                .background(Palette.surfaceContainer, in: .rect(cornerRadius: 16))
                .contentShape(.rect(cornerRadius: 16))
            }
            .buttonStyle(.plain)
            .padding([.horizontal, .top])
        }
    }

    private var historyLabel: some View {
        Label { Text(app.strings.history) } icon: {
            Image(systemName: "clock.arrow.circlepath").foregroundStyle(Palette.primary)
        }
    }

    /// ページ送り。読み込んでいる間は押せず、番号の代わりに丸を出す。1 ページに収まるときは出さない
    @ViewBuilder private var pager: some View {
        if let pagination, pagination.pageCount > 1 {
            let page = pagination.currentPage
            HStack(spacing: 12) {
                Button(app.strings.previousPage, systemImage: "chevron.left") { Task { await load(page: page - 1) } }
                    .disabled(isLoading || page <= 1)
                Text(verbatim: "\(page) / \(pagination.pageCount)")
                    .font(.subheadline.monospacedDigit())
                    .opacity(isLoading ? 0 : 1)
                    .overlay { if isLoading { ProgressView() } }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .glassEffect(.regular, in: .capsule)
                Button(app.strings.nextPage, systemImage: "chevron.right") { Task { await load(page: page + 1) } }
                    .disabled(isLoading || !pagination.hasNext)
            }
            .labelStyle(.iconOnly)
            .buttonStyle(.glass)
            .padding(.bottom, 8)
        }
    }

    /// 失敗はバナーで知らせ、出しているページはそのまま残す（Library.failures）
    private func load(page: Int32 = 1, refresh: Bool = false) async {
        loads += 1
        let current = loads
        isLoading = true
        defer { if current == loads { isLoading = false } }
        do {
            var result = try await app.library.playlists(page: page)
            // 最後のページの中身が消えて無くなっていたら、先頭のページに戻る
            if result.playlists.isEmpty, page > 1 { result = try await app.library.playlists(page: 1) }
            guard current == loads else { return }
            playlists = result.playlists
            pagination = result.pagination
            error = nil
            if refresh {
                app.library.forgetPlaylistCovers()
                reloads += 1
            }
        } catch {
            if current == loads, !Task.isCancelled { self.error = error.localizedDescription }
        }
    }

    private func create() async {
        do {
            try await app.library.createPlaylist(name: newName)
            await load()
        } catch {
            self.error = error.localizedDescription
        }
    }
}

/// カード表示のときの 1 枚。一番新しく追加された作品のカバーを顔にし、空のプレイリストや読めなかったときはアイコンにする。
private struct PlaylistCard: View {
    let playlist: Playlist
    let reloads: Int
    @Environment(AppModel.self) private var app
    @State private var cover: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Group {
                // 画面の外から戻ってきたカードは作り直されるので、覚えているカバーを最初から出す
                if let cover = cover ?? app.library.cachedPlaylistCover(playlist: playlist) {
                    Cover(url: cover)
                } else {
                    Palette.primaryContainer
                        .aspectRatio(4 / 3, contentMode: .fit)
                        .overlay {
                            Image(systemName: playlist.symbol)
                                .font(.title)
                                .foregroundStyle(Palette.primary)
                        }
                }
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(app.strings.name(playlist))
                    .font(.headline)
                    .lineLimit(2, reservesSpace: true)
                Text(app.strings.worksCount(playlist.worksCount))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Palette.surfaceContainer)
        .clipShape(.rect(cornerRadius: 16))
        .contentShape(.rect(cornerRadius: 16))
        .task(id: "\(playlist.id):\(playlist.worksCount):\(playlist.mainCoverUrl):\(reloads)") {
            // 取り直せなかったら、出しているカバーのまま（try? だと失敗も「カバーなし」になって消える）
            do { cover = try await app.library.playlistCover(playlist: playlist) } catch {}
        }
    }
}

/// プレイリストの中身。ホームと同じ作品グリッドで、取得先だけプレイリストにする。自分のものなら名前の変更と削除もできる。
struct PlaylistView: View {
    let playlist: Playlist
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    /// 名前を変えた後のプレイリスト
    @State private var renamed: Playlist?
    @State private var showsRename = false
    @State private var newName = ""
    @State private var confirmsDelete = false
    @State private var text = ""
    /// 確定した検索条件。空なら全部の一覧
    @State private var submitted = ""
    @State private var selection: [Work]?

    var body: some View {
        let s = app.strings
        let current = renamed ?? playlist
        WorkGrid(selection: $selection) { [submitted] page in
            try await app.library.playlistWorks(playlist: playlist, page: page, keyword: submitted.isEmpty ? nil : submitted)
        }
            .id(submitted)
            .selectsWorks($selection, title: s.name(current))
            .searchable(text: $text, prompt: s.searchInPlaylist)
            .searchPresentationToolbarBehavior(.avoidHidingContent) // 検索タブと同じ理由
            .onSubmit(of: .search) { submitted = text.trimmingCharacters(in: .whitespaces) }
            .onChange(of: text) { if $1.isEmpty { submitted = "" } }
            .toolbar {
                if current.isEditableBy(user: app.settings.userName) {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            Button(s.rename, systemImage: "pencil") {
                                newName = current.name
                                showsRename = true
                            }
                            Button(s.delete, systemImage: "trash", role: .destructive) { confirmsDelete = true }
                        } label: {
                            Label(s.more, systemImage: "ellipsis")
                        }
                    }
                }
            }
            .alert(s.rename, isPresented: $showsRename) {
                TextField(s.rename, text: $newName)
                Button(s.cancel, role: .cancel) {}
                Button(s.save) { Task { await rename(current) } }
                    .disabled(newName.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            .confirmationDialog(s.deletePlaylistConfirm, isPresented: $confirmsDelete, titleVisibility: .visible) {
                Button(s.delete, role: .destructive) { Task { await delete(current) } }
            }
    }

    /// 失敗はバナーで知らせる（Library.failures）
    private func rename(_ current: Playlist) async {
        guard let result = try? await app.library.renamePlaylist(playlist: current, name: newName) else { return }
        renamed = result
        app.playlistEdits += 1
    }

    private func delete(_ current: Playlist) async {
        do {
            try await app.library.deletePlaylist(playlist: current)
            app.playlistEdits += 1
            dismiss()
        } catch {}
    }
}

/// 作品詳細から開くシート。行を押すとその場でプレイリストに追加・削除し、新規作成もできる。
struct PlaylistPickerSheet: View {
    let work: Work
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var playlists: [Playlist]?
    @State private var included: Set<String> = []
    @State private var error: String?
    @State private var newName = ""

    var body: some View {
        let s = app.strings
        NavigationStack {
            List {
                Section {
                    if let playlists {
                        ForEach(playlists) { playlist in
                            Button {
                                Task { await toggle(playlist) }
                            } label: {
                                HStack {
                                    Label(s.name(playlist), systemImage: playlist.symbol)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if included.contains(playlist.id) {
                                        Image(systemName: "checkmark").foregroundStyle(Palette.primary)
                                    }
                                }
                            }
                            .accessibilityAddTraits(included.contains(playlist.id) ? .isSelected : [])
                        }
                    } else {
                        ProgressView().frame(maxWidth: .infinity)
                    }
                } footer: {
                    if let error { Text(error).foregroundStyle(.red) }
                }

                Section(s.newPlaylist) {
                    HStack {
                        TextField(s.newPlaylist, text: $newName)
                            .onSubmit { Task { await create() } }
                        Button(s.create) { Task { await create() } }
                            .disabled(newName.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }
            }
            .navigationTitle(s.addToPlaylist)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.close) { dismiss() }
                }
            }
            .task { await load() }
        }
        .presentationDetents([.medium, .large])
    }

    private func load() async {
        do {
            let list = try await app.library.playlistsContaining(work: work)
            playlists = list
            included = Set(list.filter(\.exist).map(\.id))
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func toggle(_ playlist: Playlist) async {
        let include = !included.contains(playlist.id)
        // 先に見た目を変え、失敗したら戻す
        if include { included.insert(playlist.id) } else { included.remove(playlist.id) }
        do {
            try await app.library.setInPlaylist(playlist: playlist, work: work, include: include)
        } catch {
            if include { included.remove(playlist.id) } else { included.insert(playlist.id) }
            self.error = error.localizedDescription
        }
    }

    private func create() async {
        let name = newName.trimmingCharacters(in: .whitespaces)
        guard !name.isEmpty else { return }
        do {
            try await app.library.createPlaylist(name: name)
            newName = ""
            await load()
        } catch {
            self.error = error.localizedDescription
        }
    }
}

/// 一覧から選んだ作品の追加先を選ぶ。押したプレイリストに 1 回の要求でまとめて追加し、onAdded を呼んで閉じる
struct AddToPlaylistSheet: View {
    let works: [Work]
    let onAdded: (Playlist, Int) -> Void
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var playlists: [Playlist]?
    @State private var error: String?
    @State private var adding = false

    var body: some View {
        let s = app.strings
        NavigationStack {
            List {
                Section {
                    if let playlists {
                        if playlists.isEmpty { Text(s.noPlaylists).foregroundStyle(.secondary) }
                        ForEach(playlists) { playlist in
                            Button { Task { await add(to: playlist) } } label: {
                                LabeledContent {
                                    Text(s.worksCount(playlist.worksCount))
                                } label: {
                                    Label(s.name(playlist), systemImage: playlist.symbol).foregroundStyle(.primary)
                                }
                            }
                            .disabled(adding)
                        }
                    } else if error == nil {
                        ProgressView().frame(maxWidth: .infinity)
                    }
                } header: {
                    Text(s.selectedCount(works.count))
                } footer: {
                    if let error { Text(error).foregroundStyle(.red) }
                }
            }
            .navigationTitle(s.addToPlaylist)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) { dismiss() }
                }
            }
            .task {
                do {
                    playlists = try await app.library.ownedPlaylists()
                } catch {
                    self.error = error.localizedDescription
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func add(to playlist: Playlist) async {
        adding = true
        defer { adding = false }
        error = nil
        do {
            try await app.library.addToPlaylist(playlist: playlist, works: works)
            onAdded(playlist, works.count)
            dismiss()
        } catch {
            self.error = error.localizedDescription
        }
    }
}

extension Playlist {
    var symbol: String {
        switch name {
        case Playlist.companion.LIKED: "heart.fill"
        case Playlist.companion.MARKED: "bookmark.fill"
        default: "music.note.list"
        }
    }
}
