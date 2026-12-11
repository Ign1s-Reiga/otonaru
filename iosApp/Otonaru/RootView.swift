import SwiftUI

/// iPhone は下部のタブバー、iPad / Mac はファイルアプリのように左から出てくるサイドバー。
struct RootView: View {
    // 幅（size class）ではなく端末で決める。幅で切り替えると、iPad の分割表示や iPhone の横向きで
    // 画面の作りごと入れ替わり、開いていた画面が全部閉じてしまう。狭い iPad ではサイドバーが一覧画面に畳まれる
    private let usesSidebar = UIDevice.current.userInterfaceIdiom != .phone
    @State private var showsPlayer = false

    var body: some View {
        Group {
            if usesSidebar {
                SidebarRoot(showsPlayer: $showsPlayer)
            } else {
                TabRoot(showsPlayer: $showsPlayer)
            }
        }
        .sheet(isPresented: $showsPlayer) {
            NowPlayingView()
        }
    }
}

private enum Section: CaseIterable, Hashable {
    case home, search, playlists, downloads, settings

    var symbol: String {
        switch self {
        case .home: "house"
        case .search: "magnifyingglass"
        case .playlists: "music.note.list"
        case .downloads: "arrow.down.circle"
        case .settings: "gearshape"
        }
    }

    func title(_ s: Strings) -> String {
        switch self {
        case .home: s.home
        case .search: s.search
        case .playlists: s.playlists
        case .downloads: s.downloads
        case .settings: s.settings
        }
    }

    @ViewBuilder var content: some View {
        switch self {
        case .home: BrowseView()
        case .search: SearchView()
        case .playlists: PlaylistsView()
        case .downloads: DownloadsView()
        case .settings: SettingsView()
        }
    }
}

private struct TabRoot: View {
    @Binding var showsPlayer: Bool
    @Environment(AppModel.self) private var app

    var body: some View {
        TabView {
            ForEach([Section.home, .playlists, .downloads, .settings], id: \.self) { section in
                Tab(section.title(app.strings), systemImage: section.symbol) {
                    NavigationStack { section.content }
                }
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
    }
}

private struct SidebarRoot: View {
    @Binding var showsPlayer: Bool
    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player
    @State private var section: Section? = .home

    var body: some View {
        NavigationSplitView {
            List(Section.allCases, id: \.self, selection: $section) { item in
                Label(item.title(app.strings), systemImage: item.symbol)
            }
            .navigationTitle("otonaru")
        } detail: {
            NavigationStack { (section ?? .home).content }
                // 項目を切り替えたら、前の項目で開いていた画面は閉じる
                .id(section)
                // タブバーが無いので、ミニプレーヤーは画面下にガラスのカプセルで浮かせる
                .safeAreaInset(edge: .bottom) {
                    if player.current != nil {
                        MiniPlayer { showsPlayer = true }
                            .padding(.vertical, 10)
                            .glassEffect(.regular.interactive(), in: .capsule)
                            .padding(.horizontal)
                            .padding(.bottom, 8)
                            .frame(maxWidth: 560)
                    }
                }
        }
    }
}
