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
    @State private var showsLogin = false

    var body: some View {
        Form {
            Section("アカウント") {
                if let user = app.settings.userName {
                    LabeledContent("ログイン中", value: user)
                    Button("ログアウト", role: .destructive) { app.library.logout() }
                } else {
                    Button { showsLogin = true } label: {
                        Label("asmr.one のアカウントでログイン", systemImage: "person.crop.circle")
                    }
                }
            }

            Section("外観") {
                Picker("テーマ", selection: Binding(get: { app.settings.theme }, set: { app.library.setTheme(theme: $0) })) {
                    ForEach(ThemeMode.all, id: \.self) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
            }
        }
        .navigationTitle("設定")
        .sheet(isPresented: $showsLogin) { LoginSheet() }
    }
}

/// ログインは独立した作業なので、HIG に沿ってシートに分け、確定・取消をツールバーに置く。
private struct LoginSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var password = ""
    @State private var isLoggingIn = false
    @State private var loginError: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("ユーザー名", text: $name)
                        .textContentType(.username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("パスワード", text: $password)
                        .textContentType(.password)
                        .onSubmit { Task { await login() } }
                } footer: {
                    if let loginError { Text(loginError).foregroundStyle(.red) }
                }
            }
            .navigationTitle("ログイン")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("キャンセル", role: .cancel) { dismiss() }
                        .disabled(isLoggingIn)
                }
                ToolbarItem(placement: .confirmationAction) {
                    if isLoggingIn {
                        ProgressView()
                    } else {
                        Button("ログイン") { Task { await login() } }
                            .disabled(name.isEmpty || password.isEmpty)
                    }
                }
            }
        }
        .presentationDetents([.medium])
        .interactiveDismissDisabled(isLoggingIn)
    }

    private func login() async {
        guard !isLoggingIn, !name.isEmpty, !password.isEmpty else { return }
        isLoggingIn = true
        defer { isLoggingIn = false }
        do {
            try await app.library.login(name: name, password: password)
            dismiss()
        } catch {
            loginError = error.localizedDescription
        }
    }
}
