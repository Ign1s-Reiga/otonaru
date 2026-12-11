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
    @State private var name = ""
    @State private var password = ""
    @State private var isLoggingIn = false
    @State private var loginError: String?

    var body: some View {
        Form {
            Section("外観") {
                Picker("テーマ", selection: Binding(get: { app.settings.theme }, set: { app.library.setTheme(theme: $0) })) {
                    ForEach(ThemeMode.all, id: \.self) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
            }

            Section {
                if let user = app.settings.userName {
                    LabeledContent("ログイン中", value: user)
                    Button("ログアウト", role: .destructive) { app.library.logout() }
                } else {
                    TextField("ユーザー名", text: $name)
                        .textContentType(.username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("パスワード", text: $password)
                        .textContentType(.password)
                        .onSubmit { Task { await login() } }
                    Button {
                        Task { await login() }
                    } label: {
                        if isLoggingIn { ProgressView() } else { Text("ログイン") }
                    }
                    .disabled(isLoggingIn || name.isEmpty || password.isEmpty)
                }
            } header: {
                Text("アカウント")
            } footer: {
                if let loginError { Text(loginError).foregroundStyle(.red) }
            }
        }
        .navigationTitle("設定")
    }

    private func login() async {
        guard !isLoggingIn, !name.isEmpty, !password.isEmpty else { return }
        isLoggingIn = true
        defer { isLoggingIn = false }
        do {
            try await app.library.login(name: name, password: password)
            password = ""
            loginError = nil
        } catch {
            loginError = error.localizedDescription
        }
    }
}
