import Shared
import SwiftUI

/// asmr.one の視聴進捗ごとの作品一覧（サイトのお気に入り → 進捗と同じ）。未ログインならログインを促す。
struct HistoryView: View {
    @Environment(AppModel.self) private var app
    @State private var progress = ListenProgress.listening
    @State private var selection: [Work]?

    var body: some View {
        let s = app.strings
        Group {
            if app.settings.userName == nil {
                ContentUnavailableView(s.loginRequired, systemImage: "person.crop.circle", description: Text(s.loginRequiredHint))
            } else {
                WorkGrid(selection: $selection) { [progress] page in try await app.library.progressWorks(progress: progress, page: page) }
                    .id(progress)
                    .safeAreaInset(edge: .top) {
                        Picker(s.progress, selection: $progress) {
                            ForEach(ListenProgress.companion.all, id: \.self) { Text(s.label($0)).tag($0) }
                        }
                        .pickerStyle(.segmented)
                        .padding(.horizontal)
                        .padding(.bottom, 8)
                    }
            }
        }
        .selectsWorks($selection, title: s.history)
    }
}
