import SwiftUI

/// タブバー上の Liquid Glass アクセサリに載るミニプレーヤー。
struct MiniPlayer: View {
    let open: () -> Void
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

                    Text(player.current?.title ?? "再生していません")
                        .font(.subheadline.weight(.medium))
                        .lineLimit(1)
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .disabled(player.current == nil)
            .accessibilityHint("再生画面を開く")

            Group {
                Button(player.isPlaying ? "一時停止" : "再生", systemImage: player.isPlaying ? "pause.fill" : "play.fill", action: player.toggle)
                Button("次へ", systemImage: "forward.fill", action: player.next)
            }
            .labelStyle(.iconOnly)
            .disabled(player.current == nil)
        }
        .padding(.horizontal, 16)
    }
}

struct NowPlayingView: View {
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
                .accessibilityLabel("再生位置")
                HStack {
                    Text(format(shownPosition))
                    Spacer()
                    Text("-" + format(max(player.duration - shownPosition, 0)))
                }
                .font(.caption.monospacedDigit())
                .foregroundStyle(.secondary)
            }

            // 操作ボタンはコントロール層なので Liquid Glass。中央の再生ボタンだけ MD3 primary で強調
            GlassEffectContainer(spacing: 20) {
                HStack(spacing: 20) {
                    Button("前へ", systemImage: "backward.fill", action: player.previous)
                        .buttonStyle(.glass)
                        .controlSize(.large)
                    Button(player.isPlaying ? "一時停止" : "再生", systemImage: player.isPlaying ? "pause.fill" : "play.fill", action: player.toggle)
                        .buttonStyle(.glassProminent)
                        .controlSize(.extraLarge)
                    Button("次へ", systemImage: "forward.fill", action: player.next)
                        .buttonStyle(.glass)
                        .controlSize(.large)
                }
                .labelStyle(.iconOnly)
                .buttonBorderShape(.circle)
                .font(.title2)
            }
        }
        .padding(24)
        .presentationDragIndicator(.visible)
    }

    private func format(_ seconds: Double) -> String {
        Duration.seconds(seconds).formatted(.time(pattern: seconds >= 3600 ? .hourMinuteSecond : .minuteSecond))
    }
}
