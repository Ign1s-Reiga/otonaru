import SwiftUI

@main
struct OtonaruApp: App {
    @State private var app = AppModel()
    @State private var player = PlayerModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(app)
                .environment(player)
                .tint(Palette.primary)
                .preferredColorScheme(app.colorScheme)
        }
    }
}
