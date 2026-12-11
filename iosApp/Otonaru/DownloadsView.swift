import Shared
import SwiftUI

struct DownloadsView: View {
    @Environment(AppModel.self) private var app
    @State private var works: [Work] = []

    var body: some View {
        List(works) { work in
            NavigationLink(value: work) {
                HStack(spacing: 12) {
                    Cover(url: work.thumbnailCoverUrl)
                        .frame(width: 64)
                        .clipShape(.rect(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(work.title).lineLimit(2)
                        Text(work.name)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
        .overlay {
            if works.isEmpty {
                ContentUnavailableView(
                    app.strings.noDownloads,
                    systemImage: "arrow.down.circle",
                    description: Text(app.strings.noDownloadsHint)
                )
            }
        }
        .navigationTitle(app.strings.downloads)
        .navigationDestination(for: Work.self) { WorkView(work: $0) }
        // キューの増減（開始・完了）のときだけディスクを読み直す
        .task(id: app.progress.keys.sorted()) { works = app.library.downloadedWorks() }
    }
}
