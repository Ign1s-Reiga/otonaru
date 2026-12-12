import SwiftUI
import UIKit

/// iPhone は下部のタブバー。iPad / Mac は上部のタブバーで、左上のボタンからサイドバーに切り替えられる。
/// サイドバーは画面を分割せず、ファイルアプリのように左からコンテンツの上に重なって出る。
struct RootView: View {
    // ミニプレーヤーの置き場所は端末で決める（端末は変わらないので、実行中に画面の作りが入れ替わることはない）
    private let isPhone = UIDevice.current.userInterfaceIdiom == .phone
    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player
    @State private var showsPlayer = false

    var body: some View {
        Group {
            if isPhone {
                // Liquid Glass のタブバー：スクロールで縮み、ミニプレーヤーをその上に載せる
                tabs
                    .tabBarMinimizeBehavior(.onScrollDown)
                    .tabViewBottomAccessory {
                        MiniPlayer { showsPlayer = true }
                    }
            } else {
                tabs
            }
        }
        .sheet(isPresented: $showsPlayer) {
            NowPlayingView()
        }
        // iOS にトーストは無いので、システムの通知バナーのように上からガラスのカプセルを数秒だけ出す
        .overlay(alignment: .top) {
            if let message = app.failureMessage {
                Label(message, systemImage: "wifi.exclamationmark")
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .glassEffect(.regular, in: .capsule)
                    .padding(.top, 8)
                    .transition(.move(edge: .top).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: app.failureMessage)
    }

    private var tabs: some View {
        TabView {
            ForEach(Section.allCases, id: \.self) { section in
                Tab(section.title(app.strings), systemImage: section.symbol) {
                    tabContent { section.content }
                }
            }
            Tab(role: .search) {
                tabContent { SearchView() }
            }
        }
        .tabViewStyle(.sidebarAdaptable)
    }

    /// 各タブの中身。上部タブバーの iPad では、ミニプレーヤーを画面下にガラスのカプセルで浮かせ、その分をここで空ける
    /// （TabView 全体に付けると、各タブの中身まで余白が届くとは限らず、リストの最後がカプセルの下に隠れうる）
    private func tabContent<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        NavigationStack { content() }
            .background(SidebarOverlap())
            .safeAreaInset(edge: .bottom) {
                if !isPhone, player.current != nil {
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

private enum Section: CaseIterable, Hashable {
    case home, playlists, history, downloads, settings

    var symbol: String {
        switch self {
        case .home: "house"
        case .playlists: "music.note.list"
        case .history: "clock.arrow.circlepath"
        case .downloads: "arrow.down.circle"
        case .settings: "gearshape"
        }
    }

    func title(_ s: Strings) -> String {
        switch self {
        case .home: s.home
        case .playlists: s.playlists
        case .history: s.history
        case .downloads: s.downloads
        case .settings: s.settings
        }
    }

    @ViewBuilder var content: some View {
        switch self {
        case .home: BrowseView()
        case .playlists: PlaylistsView()
        case .history: HistoryView()
        case .downloads: DownloadsView()
        case .settings: SettingsView()
        }
    }
}

/// SwiftUI の TabView にはサイドバーをコンテンツに重ねる指定が無いので、裏にある UITabBarController に直接指定する。
/// 見つからなければ何もしない（その場合は OS 標準どおり、サイドバーの分だけコンテンツが右にずれる）。
private struct SidebarOverlap: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> Probe { Probe() }
    func updateUIViewController(_ controller: Probe, context: Context) {}

    final class Probe: UIViewController {
        override func viewDidLoad() {
            super.viewDidLoad()
            view.isUserInteractionEnabled = false
        }

        override func viewWillAppear(_ animated: Bool) {
            super.viewWillAppear(animated)
            tabBarController?.sidebar.preferredLayout = .overlap
        }
    }
}
