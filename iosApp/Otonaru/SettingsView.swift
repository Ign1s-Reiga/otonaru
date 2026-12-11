import Shared
import SwiftUI

extension ThemeMode {
    static let all: [ThemeMode] = [.system, .light, .dark]

    var label: String {
        switch self {
        case .light: "ライト"
        case .dark: "ダーク"
        default: "システム"
        }
    }
}

struct SettingsView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        Form {
            Section("外観") {
                Picker("テーマ", selection: Binding(get: { app.settings.theme }, set: { app.library.setTheme(theme: $0) })) {
                    ForEach(ThemeMode.all, id: \.self) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
            }
        }
        .navigationTitle("設定")
    }
}
