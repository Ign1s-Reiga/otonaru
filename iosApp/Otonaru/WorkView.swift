import Shared
import SwiftUI

struct WorkView: View {
    let work: Work

    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var tracks: [Track]?
    @State private var showsPlaylists = false
    @State private var search: SearchQuery?
    @State private var showsDetails = false
    /// 自分の評価・感想・視聴進捗を含む作品情報（ログイン中だけ読む）
    @State private var review: Work?
    @State private var progressError: String?
    @State private var reviewLoading = false
    @State private var reviewFailed = false
    /// 開いているフォルダー（作品ルートからの相対パス。ルートは ""）
    @State private var path = ""
    @State private var error: String?

    var body: some View {
        List {
            Section { header }
                .listRowBackground(Color.clear)

            Section {
                if let tracks {
                    // 作品のフォルダー階層をたどる
                    let folder = ModelsKt.folder(tracks, path: path)
                    ForEach(folder.folders, id: \.self) { name in
                        Button { path = folder.child(name: name) } label: {
                            Label(name, systemImage: "folder.fill")
                        }
                    }
                    ForEach(folder.tracks) { track in
                        TrackRow(work: work, track: track, isCurrent: player.current?.id == track.id) {
                            play(track, in: folder.tracks)
                        }
                    }
                } else if let error {
                    ContentUnavailableView {
                        Label(app.strings.loadFailed, systemImage: "wifi.exclamationmark")
                    } description: {
                        Text(error)
                    } actions: {
                        Button(app.strings.retry) { Task { await load() } }
                    }
                } else {
                    ProgressView().frame(maxWidth: .infinity)
                }
            } header: {
                // 見出しの横に今いるフォルダーまでの道筋を出し、押した階層へ戻る。長いときは右端（今いる階層）を見せる
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 4) {
                        crumb(app.strings.tracks, to: "")
                        ForEach(ModelsKt.crumbs(path: path), id: \.self) { crumb in
                            Image(systemName: "chevron.right").imageScale(.small)
                            self.crumb(crumb.components(separatedBy: "/").last ?? crumb, to: crumb)
                        }
                    }
                }
                .defaultScrollAnchor(.trailing)
                .defaultScrollAnchor(.trailing, for: .sizeChanges) // 階層を進んで長くなっても今いる階層を見せる
                .textCase(nil)
            }
        }
        .navigationDestination(item: $search) { SearchResultsView(query: $0) }
        .navigationTitle(work.sourceId)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                // 開いているフォルダーの音声を流す（フォルダーしか無い階層では作品全体）
                Button(app.strings.playAll, systemImage: "play.fill") {
                    if let tracks {
                        let inFolder = ModelsKt.folder(tracks, path: path).tracks
                        let queue = inFolder.isEmpty ? tracks : inFolder
                        if let first = queue.first { play(first, in: queue) }
                    }
                }
                // 評価・販売数・金額・DLsite へのリンクなどはこのシートに
                Button(app.strings.workDetails, systemImage: "info.circle") { showsDetails = true }
                Button(app.strings.downloadAll, systemImage: "arrow.down.circle") {
                    if let tracks { app.library.download(work: work, tracks: tracks) }
                }
                if app.settings.userName != nil {
                    Button(app.strings.addToPlaylist, systemImage: "text.badge.plus") { showsPlaylists = true }
                    // サイトの作品ページと同じ視聴進捗。読めていなければ、押したときに読み直す。
                    // 開いた直後の失敗はアラートにせず、アイコンで示す
                    if review == nil {
                        Button(
                            reviewFailed ? app.strings.progressLoadFailed : app.strings.progress,
                            systemImage: reviewFailed ? "exclamationmark.circle" : "headphones"
                        ) {
                            Task { await loadReview(showsError: true) }
                        }
                        .disabled(reviewLoading)
                    } else {
                        Menu {
                            ForEach(ListenProgress.companion.all, id: \.self) { progress in
                                Button { setProgress(progress) } label: {
                                    if review?.listenProgress == progress {
                                        Label(app.strings.label(progress), systemImage: "checkmark")
                                    } else {
                                        Text(app.strings.label(progress))
                                    }
                                }
                            }
                        } label: {
                            Label(app.strings.progress, systemImage: "headphones")
                        }
                    }
                }
            }
        }
        .task { await load() }
        .task(id: app.settings.userName) {
            review = nil
            reviewFailed = false
            if app.settings.userName != nil { await loadReview(showsError: false) }
        }
        .alert(app.strings.progress, isPresented: Binding(get: { progressError != nil }, set: { if !$0 { progressError = nil } })) {
            Button(app.strings.close) {}
        } message: {
            Text(progressError ?? "")
        }
        .sheet(isPresented: $showsPlaylists) { PlaylistPickerSheet(work: work) }
        .sheet(isPresented: $showsDetails) { WorkDetailsSheet(work: work) }
    }

    private var header: some View {
        Group {
            if sizeClass == .regular {
                // iPad など幅が広いときは、デスクトップと同じくカバーの右に情報を並べる（横向きでカバーが画面を占めないように）
                HStack(alignment: .top, spacing: 24) {
                    cover.frame(width: 360)
                    info.frame(maxWidth: .infinity, alignment: .leading)
                }
            } else {
                VStack(alignment: .leading, spacing: 10) {
                    cover
                    info
                }
            }
        }
        .listRowInsets(EdgeInsets(top: 8, leading: 0, bottom: 8, trailing: 0))
    }

    private var cover: some View {
        Cover(url: work.mainCoverUrl)
            .clipShape(.rect(cornerRadius: 20))
    }

    private var info: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(work.title)
                .font(.title3.bold())
            let details = [
                work.releaseDate,
                work.duration.map { formatDuration(Double(truncating: $0)) } ?? "",
            ].filter { !$0.isEmpty }
            if !details.isEmpty {
                Text(details.joined(separator: " · "))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            // サイトの作品ページと同じく年齢指定・字幕・他の言語版を出す
            let age = app.strings.age(work.ageCategory)
            if age != nil || work.hasSubtitle || !work.otherEditions.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        if let age { InfoLabel(text: age) }
                        if work.hasSubtitle { InfoLabel(text: app.strings.subtitles) }
                        ForEach(work.otherEditions, id: \.id) { edition in
                            Button { search = SearchQuery(title: edition.lang, keyword: edition.sourceId) } label: {
                                Label(edition.lang, systemImage: "character.bubble").font(.subheadline)
                            }
                            .buttonStyle(.borderless)
                        }
                    }
                }
            }
            // サークル・CV・タグはサイトの検索構文（$circle:名前$ など）で絞り込む。
            // List の 1 行に複数のボタンを置くので borderless にして、押したものだけが反応するようにする
            if !work.name.isEmpty {
                Button { search = SearchQuery(title: work.name, keyword: "$circle:\(work.name)$") } label: {
                    Label(work.name, systemImage: "person.2").font(.subheadline)
                }
                .buttonStyle(.borderless)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(work.vas, id: \.id) { va in
                        Button { search = SearchQuery(title: "CV: \(va.name)", keyword: "$va:\(va.name)$") } label: {
                            Label(va.name, systemImage: "mic").font(.subheadline)
                        }
                        .buttonStyle(.borderless)
                        .padding(.trailing, 8)
                    }
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(work.tags, id: \.id) { tag in
                        let label = tag.label(language: app.settings.language)
                        Button { search = SearchQuery(title: "#\(label)", keyword: "$tag:\(tag.name)$") } label: {
                            Text(label)
                                .font(.caption)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .foregroundStyle(Palette.onSecondaryContainer)
                                .background(Palette.secondaryContainer, in: .capsule)
                        }
                        .buttonStyle(.borderless)
                    }
                }
            }
        }
    }

    private func loadReview(showsError: Bool) async {
        reviewLoading = true
        defer { reviewLoading = false }
        do {
            review = try await app.library.review(work: work)
            reviewFailed = false
        } catch {
            reviewFailed = true
            if showsError { progressError = app.strings.progressLoadFailed }
        }
    }

    /// 評価と感想は読んだ値をそのまま送り直す。失敗はアラートで知らせる
    private func setProgress(_ progress: ListenProgress) {
        guard let current = review else { return }
        Task {
            do {
                review = try await app.library.setProgress(review: current, progress: progress)
            } catch {
                progressError = app.strings.progressSaveFailed
            }
        }
    }

    private func load() async {
        error = nil
        do {
            tracks = try await app.library.tracks(work: work)
        } catch {
            self.error = error.localizedDescription
        }
    }

    @ViewBuilder private func crumb(_ title: String, to target: String) -> some View {
        if target == path {
            Text(title).foregroundStyle(.primary)
        } else {
            Button(title) { path = target }.buttonStyle(.borderless)
        }
    }

    private func play(_ track: Track, in tracks: [Track]) {
        let items = tracks.compactMap { t -> PlayerModel.Item? in
            let uri = app.library.playbackUri(work: work, track: t)
            let isLocal = uri.hasPrefix("/")
            let url = isLocal ? URL(fileURLWithPath: uri) : URL(string: uri)
            return url.map {
                // キューは再生前に作るので、後でダウンロードを消しても流せるよう配信 URL を添える
                PlayerModel.Item(
                    id: t.id, title: t.title, artist: work.name, artworkURL: URL(string: work.mainCoverUrl), url: $0,
                    fallbackURL: isLocal ? URL(string: t.streamUrl) : nil
                )
            }
        }
        player.play(items, at: items.firstIndex { $0.id == track.id } ?? 0)
    }
}

private func formatDuration(_ seconds: Double) -> String {
    Duration.seconds(seconds).formatted(.time(pattern: seconds >= 3600 ? .hourMinuteSecond : .minuteSecond))
}

/// 押せない小さな札（年齢指定・字幕あり）。
private struct InfoLabel: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.caption.bold())
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .foregroundStyle(Palette.onSecondaryContainer)
            .background(Palette.secondaryContainer, in: .rect(cornerRadius: 6))
    }
}

/// サイトの作品ページにある情報をすべて見せるシート。DLsite の作品ページも開ける。
private struct WorkDetailsSheet: View {
    let work: Work
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let s = app.strings
        NavigationStack {
            List {
                Section {
                    Text(work.title).font(.headline)
                    row(s.workNumber, work.sourceId)
                    row(s.circle, work.name)
                    row(s.voiceActors, work.vaNames)
                    row(s.releaseDate, work.releaseDate)
                    row(s.addedDate, work.createDate)
                    row(s.durationLabel, work.duration.map { formatDuration(Double(truncating: $0)) } ?? "")
                    row(s.priceLabel, work.price > 0 ? "\(work.price) JPY" : "")
                    row(s.sales, "\(work.dlCount)")
                    row(s.reviewCount, "\(work.reviewCount)")
                    row(s.ageRating, s.age(work.ageCategory) ?? "")
                    row(s.subtitleLabel, work.hasSubtitle ? s.yes : s.no)
                    row(s.otherLanguages, work.otherEditions.map { "\($0.lang)（\($0.sourceId)）" }.joined(separator: "\n"))
                }
                if work.rateCount > 0 {
                    // 星ごとの人数（サイトの評価の内訳と同じ）
                    Section("\(s.ratingLabel)  ★ \(work.rating.formatted())（\(work.rateCount)）") {
                        ForEach(work.rateCountDetail.sorted { $0.point > $1.point }, id: \.point) { rate in
                            HStack(spacing: 8) {
                                Text("\(rate.point)★").font(.caption).frame(width: 32, alignment: .leading)
                                ProgressView(value: Double(rate.ratio), total: 100).tint(Palette.primary)
                                Text("\(rate.count)").font(.caption).monospacedDigit().frame(width: 56, alignment: .trailing)
                            }
                        }
                    }
                }
                if let url = work.dlsiteUrl.flatMap(URL.init(string:)) {
                    Section {
                        Link(destination: url) { Label(s.openDlsite, systemImage: "safari") }
                    }
                }
            }
            .navigationTitle(s.workDetails)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(s.close) { dismiss() } }
            }
        }
    }

    @ViewBuilder
    private func row(_ label: String, _ value: String) -> some View {
        if !value.isEmpty { LabeledContent(label, value: value) }
    }
}

private struct TrackRow: View {
    let work: Work
    let track: Track
    let isCurrent: Bool
    let play: () -> Void

    @Environment(AppModel.self) private var app
    @State private var confirmsDelete = false
    @State private var deleteFailed = false

    var body: some View {
        HStack(spacing: 12) {
            Button(action: play) {
                HStack(spacing: 12) {
                    Image(systemName: isCurrent ? "waveform" : "play.circle")
                        .symbolEffect(.variableColor.iterative, isActive: isCurrent)
                        .foregroundStyle(Palette.primary)
                        .frame(width: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(track.title).lineLimit(2)
                        Text(detail)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityHint(isCurrent ? app.strings.nowPlaying : app.strings.play)

            downloadState
        }
        .listRowBackground(isCurrent ? Palette.primaryContainer.opacity(0.5) : nil)
    }

    private var detail: String {
        // フォルダーは開いている階層で分かるので、時間だけ出す
        Duration.seconds(track.duration).formatted(.time(pattern: .minuteSecond))
    }

    @ViewBuilder private var downloadState: some View {
        let value = app.progress[track.id]
        let _ = app.deletions // 削除は progress を動かさないので、これも読んで描き直させる
        if let value, value >= 0 {
            ProgressRing(value: Double(value))
                .frame(width: 22, height: 22)
                .accessibilityLabel(app.strings.downloading(Int(value * 100)))
        } else if app.library.localPath(work: work, track: track) != nil {
            Button(app.strings.delete, systemImage: "checkmark.circle.fill") { confirmsDelete = true }
                .labelStyle(.iconOnly)
                .buttonStyle(.borderless)
                .foregroundStyle(Palette.primary)
                .confirmationDialog(app.strings.deleteDownloadConfirm, isPresented: $confirmsDelete, titleVisibility: .visible) {
                    Button(app.strings.delete, role: .destructive) {
                        do { try app.library.deleteDownload(work: work, track: track) } catch { deleteFailed = true }
                    }
                }
                .alert(app.strings.deleteFailed, isPresented: $deleteFailed) { Button(app.strings.close) {} }
        } else {
            Button(
                value == nil ? app.strings.download : app.strings.retry,
                systemImage: value == nil ? "arrow.down.circle" : "exclamationmark.arrow.circlepath"
            ) {
                app.library.download(work: work, tracks: [track])
            }
            .labelStyle(.iconOnly)
            .buttonStyle(.borderless)
        }
    }
}

private struct ProgressRing: View {
    let value: Double

    var body: some View {
        ZStack {
            Circle().stroke(Palette.primary.opacity(0.2), lineWidth: 3)
            Circle()
                .trim(from: 0, to: value)
                .stroke(Palette.primary, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .animation(.default, value: value)
    }
}
