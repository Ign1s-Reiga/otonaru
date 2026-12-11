import SwiftUI

struct RootView: View {
    @Environment(AppModel.self) private var app
    @State private var showsPlayer = false

    var body: some View {
        TabView {
            Tab(app.strings.home, systemImage: "house") {
                NavigationStack { BrowseView() }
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
