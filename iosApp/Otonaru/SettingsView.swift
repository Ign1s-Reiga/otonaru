import Shared
import SwiftUI

extension ThemeMode {
    static let all: [ThemeMode] = [.system, .light, .dark]
}

extension StreamQuality {
    static let all: [StreamQuality] = [.smooth, .quality]
}

private let seekOptions: [Int32] = [5, 10, 15, 30]

struct SettingsView: View {
    @Environment(AppModel.self) private var app
    @State private var showsLogin = false
    @State private var localServer = ""
    @State private var filter = ""
    @State private var filterSuggestions: [Suggestion] = []
    @FocusState private var filterFocused: Bool

    var body: some View {
        let s = app.strings
        Form {
            Section(s.account) {
                if let user = app.settings.userName {
                    LabeledContent(s.loggedIn, value: user)
                    Button(s.logout, role: .destructive) { app.library.logout() }
                } else {
                    Button { showsLogin = true } label: {
                        Label(s.loginHint, systemImage: "person.crop.circle")
                    }
                }
            }

            Section(s.general) {
                Picker(s.language, selection: binding(\.language, app.library.setLanguage(language:))) {
                    ForEach(Language.companion.all, id: \.self) { Text($0.label).tag($0) }
                }
                Picker(s.server, selection: binding(\.server, app.library.setServer(server:))) {
                    ForEach(Server.companion.all, id: \.self) { Text($0.label).tag($0) }
                }
                Picker(s.theme, selection: binding(\.theme, app.library.setTheme(theme:))) {
                    ForEach(ThemeMode.all, id: \.self) { Text(s.label($0)).tag($0) }
                }
            }

            Section {
                TextField("http://192.168.1.10:8888", text: $localServer)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .onSubmit(saveLocalServer)
            } header: {
                Text(s.localServer)
            } footer: {
                Text(s.localServerHint)
            }

            Section {
                // 一文字ごとに一覧を取り直さないよう、確定（改行）か画面を離れたときに保存する
                TextField(s.globalFilter, text: $filter)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($filterFocused)
                    .onSubmit(saveFilter)
                    .task(id: "\(filterFocused)|\(filter)") {
                        filterSuggestions = filterFocused ? await app.suggestions(for: filter) : []
                    }
                // 入力中だけ欄の下に候補を出す。選ぶと欄の中身がその条件に置き換わる（保存は確定か画面を離れたとき）
                ForEach(filterSuggestions.prefix(5), id: \.text) { suggestion in
                    Button { filter = suggestion.text } label: { SuggestionLabel(suggestion: suggestion) }
                        .foregroundStyle(.primary)
                }
            } header: {
                Text(s.searchSettings)
            } footer: {
                Text(s.globalFilterHint)
            }

            Section(s.player) {
                Picker(s.forwardSeek, selection: binding(\.forwardSeconds, app.library.setForwardSeconds(seconds:))) {
                    ForEach(seekOptions, id: \.self) { Text(s.seconds($0)).tag($0) }
                }
                Picker(s.rewindSeek, selection: binding(\.rewindSeconds, app.library.setRewindSeconds(seconds:))) {
                    ForEach(seekOptions, id: \.self) { Text(s.seconds($0)).tag($0) }
                }
                Picker(s.streamingQuality, selection: binding(\.quality, app.library.setQuality(quality:))) {
                    ForEach(StreamQuality.all, id: \.self) { Text(s.label($0)).tag($0) }
                }
            }
        }
        .navigationTitle(s.settings)
        .sheet(isPresented: $showsLogin) { LoginSheet() }
        .onAppear {
            filter = app.settings.globalFilter
            localServer = app.settings.localServer
        }
        .onChange(of: app.settings.localServer) { localServer = $1 } // 保存すると http:// などが補われる
        .onDisappear {
            saveFilter()
            saveLocalServer()
        }
    }

    /// 確定（改行）か画面を離れたときに保存する。URL として読めなければ、変えずにバナーで知らせる
    private func saveLocalServer() {
        guard localServer != app.settings.localServer else { return }
        if !app.library.setLocalServer(url: localServer) {
            app.show(app.strings.invalidUrl, symbol: "exclamationmark.triangle")
        }
    }

    private func saveFilter() {
        if filter != app.settings.globalFilter { app.library.setGlobalFilter(filter: filter) }
    }

    /// 設定値は Kotlin 側が持つので、読み取りは app.settings、書き込みは Library のセッター経由にする。
    private func binding<T>(_ keyPath: KeyPath<Settings, T>, _ set: @escaping (T) -> Void) -> Binding<T> {
        Binding(get: { app.settings[keyPath: keyPath] }, set: set)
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
        let s = app.strings
        NavigationStack {
            Form {
                Section {
                    TextField(s.userName, text: $name)
                        .textContentType(.username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField(s.password, text: $password)
                        .textContentType(.password)
                        .onSubmit { Task { await login() } }
                } footer: {
                    if let loginError { Text(loginError).foregroundStyle(.red) }
                }
            }
            .navigationTitle(s.login)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel, role: .cancel) { dismiss() }
                        .disabled(isLoggingIn)
                }
                ToolbarItem(placement: .confirmationAction) {
                    if isLoggingIn {
                        ProgressView()
                    } else {
                        Button(s.login) { Task { await login() } }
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
            loginError = app.strings.loginError(error)
        }
    }
}
