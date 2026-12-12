import Shared
import SwiftUI

struct DownloadsView: View {
    @Environment(AppModel.self) private var app
    @State private var works: [Work] = []
    @State private var deleting: Work?
    @State private var deleteFailed = false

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
            // 確認してから消すので、行を即座に消す destructive ロールは使わない
            .swipeActions {
                Button(app.strings.delete, systemImage: "trash") { deleting = work }
                    .tint(.red)
            }
        }
        .confirmationDialog(
            app.strings.deleteWorkConfirm,
            isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
            titleVisibility: .visible,
            presenting: deleting
        ) { work in
            Button(app.strings.delete, role: .destructive) {
                Task {
                    do { try await app.library.deleteWork(work: work) } catch { deleteFailed = true }
                }
            }
        }
        .alert(app.strings.deleteFailed, isPresented: $deleteFailed) { Button(app.strings.close) {} }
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
        .onChange(of: app.deletions) { works = app.library.downloadedWorks() }
    }
}
