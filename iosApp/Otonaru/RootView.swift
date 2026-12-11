import SwiftUI

struct RootView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var showsPlayer = false

    var body: some View {
        TabView {
            Tab(app.strings.home, systemImage: "house") {
                tabContent { BrowseView() }
            }
            Tab(app.strings.playlists, systemImage: "music.note.list") {
                tabContent { PlaylistsView() }
            }
            Tab(app.strings.downloads, systemImage: "arrow.down.circle") {
                tabContent { DownloadsView() }
            }
            Tab(app.strings.settings, systemImage: "gearshape") {
                tabContent { SettingsView() }
            }
            Tab(role: .search) {
                tabContent { SearchView() }
            }
        }
        // iPad / Mac は TabView を上部に出すので、タブバーだけ compact 扱いにして iPhone と同じく下部に固定する
        .environment(\.horizontalSizeClass, .compact)
        // Liquid Glass のタブバー：スクロールで縮み、ミニプレーヤーをその上に載せる
        .tabBarMinimizeBehavior(.onScrollDown)
        .tabViewBottomAccessory {
            MiniPlayer { showsPlayer = true }
        }
        .sheet(isPresented: $showsPlayer) {
            NowPlayingView()
        }
    }

    /// 中身には本来のサイズクラスを戻し、iPad の広い画面向けレイアウトはそのまま使う。
    private func tabContent(@ViewBuilder _ content: () -> some View) -> some View {
        NavigationStack { content() }
            .environment(\.horizontalSizeClass, sizeClass)
    }
}
