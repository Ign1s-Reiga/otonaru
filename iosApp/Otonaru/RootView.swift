import SwiftUI

struct RootView: View {
    @State private var showsPlayer = false

    var body: some View {
        TabView {
            Tab("ホーム", systemImage: "house") {
                NavigationStack { BrowseView() }
            }
            Tab("ダウンロード", systemImage: "arrow.down.circle") {
                NavigationStack { DownloadsView() }
            }
            Tab("設定", systemImage: "gearshape") {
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
