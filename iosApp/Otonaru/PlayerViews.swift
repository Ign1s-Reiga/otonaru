import SwiftUI

/// タブバー上の Liquid Glass アクセサリに載るミニプレーヤー。
struct MiniPlayer: View {
    let open: () -> Void
    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player

    var body: some View {
        HStack(spacing: 12) {
            Button(action: open) {
                HStack(spacing: 10) {
                    AsyncImage(url: player.current?.artworkURL) { $0.resizable().scaledToFill() } placeholder: {
                        Image(systemName: "waveform").foregroundStyle(.secondary)
                    }
                    .frame(width: 32, height: 32)
                    .clipShape(.rect(cornerRadius: 8))
                    .accessibilityHidden(true)

                    Text(player.current?.title ?? app.strings.notPlaying)
                        .font(.subheadline.weight(.medium))
                        .lineLimit(1)
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .disabled(player.current == nil)
            .accessibilityHint(app.strings.openPlayer)

            Group {
                Button(player.isPlaying ? app.strings.pause : app.strings.play, systemImage: player.isPlaying ? "pause.fill" : "play.fill", action: player.toggle)
                Button(app.strings.next, systemImage: "forward.fill", action: player.next)
            }
            .labelStyle(.iconOnly)
            .disabled(player.current == nil)
        }
        .padding(.horizontal, 16)
    }
}

struct NowPlayingView: View {
    /// 再生中の作品のページを開く（シートを閉じて、今のタブに積む）
    let openWork: (String) -> Void
    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player
    @State private var scrub: Double?

    private var shownPosition: Double { scrub ?? player.position }

    var body: some View {
        VStack(spacing: 28) {
            Palette.surfaceContainer
                .aspectRatio(4 / 3, contentMode: .fit)
                .overlay {
                    AsyncImage(url: player.current?.artworkURL) { $0.resizable().scaledToFill() } placeholder: { EmptyView() }
                }
                .clipShape(.rect(cornerRadius: 24))
                .shadow(color: .black.opacity(0.2), radius: 20, y: 10)
                .accessibilityHidden(true)

            VStack(spacing: 6) {
                Text(player.current?.title ?? "")
                    .font(.title3.bold())
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                Text(player.current?.artist ?? "")
                    .foregroundStyle(.secondary)
            }

            VStack(spacing: 4) {
                Slider(
                    value: Binding(get: { shownPosition }, set: { scrub = $0 }),
                    in: 0...max(player.duration, 1)
                ) { editing in
                    if !editing, let scrub {
                        player.seek(to: scrub)
                        self.scrub = nil
                    }
                }
                .accessibilityLabel(app.strings.playbackPosition)
                HStack {
                    Text(format(shownPosition))
                    Spacer()
                    Text("-" + format(max(player.duration - shownPosition, 0)))
                }
                .font(.caption.monospacedDigit())
                .foregroundStyle(.secondary)
            }

            // 操作ボタンはコントロール層なので Liquid Glass。中央の再生ボタンだけ MD3 primary で強調
            GlassEffectContainer(spacing: 14) {
                HStack(spacing: 14) {
                    let rewind = app.settings.rewindSeconds
                    let forward = app.settings.forwardSeconds
                    // SF Symbols は gobackward / goforward の 5・10・15・30 秒を持っている
                    Button(app.strings.rewindBy(rewind), systemImage: "gobackward.\(rewind)") {
                        player.seek(to: max(shownPosition - Double(rewind), 0))
                    }
                    .buttonStyle(.glass)
                    Button(app.strings.previous, systemImage: "backward.fill", action: player.previous)
                        .buttonStyle(.glass)
                        .controlSize(.large)
                    Button(player.isPlaying ? app.strings.pause : app.strings.play, systemImage: player.isPlaying ? "pause.fill" : "play.fill", action: player.toggle)
                        .buttonStyle(.glassProminent)
                        .controlSize(.extraLarge)
                    Button(app.strings.next, systemImage: "forward.fill", action: player.next)
                        .buttonStyle(.glass)
                        .controlSize(.large)
                    Button(app.strings.forwardBy(forward), systemImage: "goforward.\(forward)") {
                        let target = shownPosition + Double(forward)
                        player.seek(to: player.duration > 0 ? min(target, player.duration) : target)
                    }
                    .buttonStyle(.glass)
                }
                .labelStyle(.iconOnly)
                .buttonBorderShape(.circle)
                .font(.title2)
            }

            HStack(spacing: 12) {
                if let key = player.current?.workKey {
                    Button(app.strings.openWork, systemImage: "opticaldisc") { openWork(key) }
                        .font(.subheadline)
                        .buttonStyle(.glass)
                }
                SleepTimerMenu()
            }
        }
        .padding(24)
        .presentationDragIndicator(.visible)
    }

    private func format(_ seconds: Double) -> String {
        Duration.seconds(seconds).formatted(.time(pattern: seconds >= 3600 ? .hourMinuteSecond : .minuteSecond))
    }
}

/// スリープタイマー。動いている間は残り時間を数える
private struct SleepTimerMenu: View {
    @Environment(AppModel.self) private var app
    @Environment(PlayerModel.self) private var player

    var body: some View {
        let s = app.strings
        Menu {
            if player.sleep != nil {
                Button(s.sleepOff, systemImage: "xmark") { player.cancelSleep() }
            }
            ForEach([15, 30, 45, 60, 90], id: \.self) { minutes in
                Button(s.sleepMinutes(minutes)) { player.startSleepTimer(minutes: minutes) }
            }
            Button(s.sleepEndOfTrack) { player.sleepAtEndOfTrack() }
        } label: {
            Label {
                switch player.sleep {
                case .at(let end): Text(timerInterval: Date.now...end, countsDown: true).monospacedDigit()
                case .endOfTrack: Text(s.sleepEndOfTrack)
                case nil: Text(s.sleepTimer)
                }
            } icon: {
                Image(systemName: player.sleep == nil ? "moon.zzz" : "moon.zzz.fill")
            }
            .font(.subheadline)
        }
        .buttonStyle(.glass)
        .accessibilityLabel(s.sleepTimer)
    }
}
