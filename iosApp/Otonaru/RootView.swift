import SwiftUI

struct RootView: View {
    @Environment(AppModel.self) private var app
    @State private var showsPlayer = false

    var body: some View {
        TabView {
            Tab(app.strings.home, systemImage: "house") {
                NavigationStack { BrowseView() }
            }
            Tab(app.strings.playlists, systemImage: "music.note.list") {
                NavigationStack { PlaylistsView() }
            }
            Tab(app.strings.downloads, systemImage: "arrow.down.circle") {
                NavigationStack { DownloadsView() }
            }
            Tab(app.strings.settings, systemImage: "gearshape") {
                NavigationStack { SettingsView() }
            }
            Tab(role: .search) {
                NavigationStack { SearchView() }
            }
        }
        // iPhone は下部のタブバー、iPad / Mac は上部のタブバーをサイドバーに切り替えられる（各 OS の標準）
        .tabViewStyle(.sidebarAdaptable)
        // Liquid Glass のタブバー：スクロールで縮み、ミニプレーヤーをその上に載せる
        .tabBarMinimizeBehavior(.onScrollDown)
        .tabViewBottomAccessory {
            MiniPlayer { showsPlayer = true }
        }
        .sheet(isPresented: $showsPlayer) {
            NowPlayingView()
        }
    }
}
