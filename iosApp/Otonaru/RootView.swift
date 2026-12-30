import Shared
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
    @State private var tab = TabKey.section(.home)
    /// 画面に出ているタブ。幅を狭めた iPad の「その他」から開いたタブは tab に入らないので、ページを積む先はこちらで決める
    @State private var shown = TabKey.section(.home)
    /// タブごとの画面の積み重ね。プレイヤーから作品ページを開くとき、今のタブに積む
    @State private var paths: [TabKey: NavigationPath] = [:]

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
            NowPlayingView(openWork: openWork)
        }
        // iOS にトーストは無いので、システムの通知バナーのように上からガラスのカプセルを数秒だけ出す
        .overlay(alignment: .top) {
            if let message = app.failureMessage {
                Label(message, systemImage: app.failureSymbol)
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
        TabView(selection: $tab) {
            // iPhone の下部に並ぶのは 5 つまでで、あふれると検索が「その他」に隠れる。履歴はプレイリストの中から開く
            ForEach(Section.allCases.filter { !isPhone || $0 != .history }, id: \.self) { section in
                Tab(section.title(app.strings), systemImage: section.symbol, value: TabKey.section(section)) {
                    tabContent(.section(section)) { section.content }
                }
            }
            Tab(value: TabKey.search, role: .search) {
                tabContent(.search) { SearchView() }
            }
        }
        .tabViewStyle(.sidebarAdaptable)
        // サイトのサイドバーにある項目。タブにすると、sidebarOnly でも開いている間は上部タブバーに出るので、ボタンにする。
        // iPhone にはサイドバーが無いので、検索タブから開く（iPad でも、サイドバーを閉じている間はそちらから）
        .tabViewSidebarFooter {
            VStack(spacing: 0) {
                ForEach(SuggestionKind.all, id: \.self) { kind in
                    sidebarButton(app.strings.label(kind), kind.symbol) { paths[shown, default: NavigationPath()].append(kind) }
                }
                sidebarButton(app.strings.randomPlay, "shuffle") {
                    app.playRandom(on: player) { paths[shown, default: NavigationPath()].append($0) }
                }
                .disabled(app.isPickingRandom)
            }
        }
    }

    /// タブを選んだときと同じく、押したらサイドバーを閉じる
    private func sidebarButton(_ title: String, _ symbol: String, action: @escaping () -> Void) -> some View {
        Button {
            SidebarOverlap.tabs?.sidebar.isHidden = true
            action()
        } label: {
            // 色と位置は、上に並ぶタブの行に合わせる
            Label { Text(title) } icon: { Image(systemName: symbol).foregroundStyle(Color.primary) }
                .labelReservedIconWidth(28)
                .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }

    /// 各タブの中身。上部タブバーの iPad では、ミニプレーヤーを画面下にガラスのカプセルで浮かせ、その分をここで空ける
    /// （TabView 全体に付けると、各タブの中身まで余白が届くとは限らず、リストの最後がカプセルの下に隠れうる）
    private func tabContent<Content: View>(_ key: TabKey, @ViewBuilder _ content: () -> Content) -> some View {
        NavigationStack(path: Binding(get: { paths[key] ?? NavigationPath() }, set: { paths[key] = $0 })) {
            content()
                // どのタブのどの深さでも開けるよう、根元で 1 回だけ登録する
                .navigationDestination(for: Work.self) { WorkView(work: $0) }
                .navigationDestination(for: SearchQuery.self) { SearchResultsView(query: $0) }
                .navigationDestination(for: SuggestionKind.self) { NamesView(kind: $0) }
        }
        // タブの中の画面送りはすべてこの path に積む（item で出す画面と混ざると、プレイヤーから積んだときに重なり方が崩れる）
        // 作品情報を待ってから積むボタンもあるので、その間に別のタブへ移っていたら、見えないタブには積まない
        .environment(\.push, PushAction { value in
            if shown == key { paths[key, default: NavigationPath()].append(value) }
        })
        .onAppear { shown = key }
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

    private func openWork(_ key: String) {
        showsPlayer = false
        // 失敗はバナーで知らせる（Library.failures）
        Task {
            guard let work = try? await app.library.work(key: key) else { return }
            paths[shown, default: NavigationPath()].append(work)
        }
    }
}

/// 今のタブの画面に積む。ボタンの中から画面を開くときに使う（List の行では NavigationLink が行全体のリンクになるため）
struct PushAction {
    let push: (any Hashable) -> Void

    func callAsFunction(_ value: any Hashable) { push(value) }
}

extension EnvironmentValues {
    @Entry var push = PushAction { _ in }
}

private enum TabKey: Hashable {
    case section(Section)
    case search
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
    /// SwiftUI からはサイドバーを閉じられないので、見つけたものを取っておく（ウィンドウは 1 つだけ）
    static weak var tabs: UITabBarController?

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
            SidebarOverlap.tabs = tabBarController
        }
    }
}
