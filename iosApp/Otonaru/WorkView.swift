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
    @State private var error: String?

    var body: some View {
        List {
            Section { header }
                .listRowBackground(Color.clear)

            Section(app.strings.tracks) {
                if let tracks {
                    ForEach(tracks) { track in
                        TrackRow(work: work, track: track, isCurrent: player.current?.id == track.id) {
                            play(track, in: tracks)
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
            }
        }
        .navigationDestination(item: $search) { SearchResultsView(query: $0) }
        .navigationTitle(work.sourceId)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button(app.strings.playAll, systemImage: "play.fill") {
                    if let tracks, let first = tracks.first { play(first, in: tracks) }
                }
                Button(app.strings.downloadAll, systemImage: "arrow.down.circle") {
                    if let tracks { app.library.download(work: work, tracks: tracks) }
                }
                if app.settings.userName != nil {
                    Button(app.strings.addToPlaylist, systemImage: "text.badge.plus") { showsPlaylists = true }
                }
            }
        }
        .task { await load() }
        .sheet(isPresented: $showsPlaylists) { PlaylistPickerSheet(work: work) }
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

    private func load() async {
        error = nil
        do {
            tracks = try await app.library.tracks(work: work)
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func play(_ track: Track, in tracks: [Track]) {
        let items = tracks.compactMap { t -> PlayerModel.Item? in
            let uri = app.library.playbackUri(work: work, track: t)
            let url = uri.hasPrefix("/") ? URL(fileURLWithPath: uri) : URL(string: uri)
            return url.map {
                PlayerModel.Item(id: t.id, title: t.title, artist: work.name, artworkURL: URL(string: work.mainCoverUrl), url: $0)
            }
        }
        player.play(items, at: items.firstIndex { $0.id == track.id } ?? 0)
    }
}

private struct TrackRow: View {
    let work: Work
    let track: Track
    let isCurrent: Bool
    let play: () -> Void

    @Environment(AppModel.self) private var app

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
        [track.folder, Duration.seconds(track.duration).formatted(.time(pattern: .minuteSecond))]
            .filter { !$0.isEmpty }
            .joined(separator: " · ")
    }

    @ViewBuilder private var downloadState: some View {
        let value = app.progress[track.id]
        if let value, value >= 0 {
            ProgressRing(value: Double(value))
                .frame(width: 22, height: 22)
                .accessibilityLabel(app.strings.downloading(Int(value * 100)))
        } else if app.library.localPath(work: work, track: track) != nil {
            Image(systemName: "checkmark.circle.fill")
                .foregroundStyle(Palette.primary)
                .accessibilityLabel(app.strings.downloaded)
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
