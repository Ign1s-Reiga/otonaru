import AVFoundation
import MediaPlayer
import Observation
import UIKit

/// AVPlayer によるバックグラウンド再生。ロック画面・コントロールセンター・イヤホン操作に対応。
@MainActor @Observable
final class PlayerModel {
    struct Item: Equatable {
        let id: String
        let title: String
        let artist: String
        let artworkURL: URL?
        let url: URL
        /// url がローカルファイルのときだけ付ける配信 URL。再生までにファイルが消されていたらこちらを流す
        var fallbackURL: URL? = nil
        /// 作品の Work.key。プレイヤー画面から作品ページを開くのに使う
        var workKey: String? = nil
    }

    private(set) var queue: [Item] = []
    private(set) var index = 0
    private(set) var isPlaying = false
    private(set) var position: Double = 0
    private(set) var duration: Double = 0
    var current: Item? { queue.indices.contains(index) ? queue[index] : nil }

    enum Sleep: Equatable {
        case at(Date)
        case endOfTrack
    }

    /// スリープタイマー。nil は止まっている
    private(set) var sleep: Sleep?
    @ObservationIgnored private var sleepTask: Task<Void, Never>?

    @ObservationIgnored private let player = AVPlayer()
    @ObservationIgnored private var observers: [Any] = []
    @ObservationIgnored private var statusObservation: NSKeyValueObservation?
    @ObservationIgnored private var artwork: MPMediaItemArtwork?

    init() {
        // 音声作品なので spokenAudio（ナビ音声などでは一時停止し、ダッキングしない）
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)

        observers.append(player.addPeriodicTimeObserver(
            forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main
        ) { [weak self] time in
            MainActor.assumeIsolated { self?.tick(time) }
        })
        observers.append(NotificationCenter.default.addObserver(
            forName: AVPlayerItem.didPlayToEndTimeNotification, object: nil, queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated { self?.trackEnded() }
        })
        // 電話などの割り込みでも状態がずれないよう、再生状態は AVPlayer から読む
        statusObservation = player.observe(\.timeControlStatus) { [weak self] player, _ in
            Task { @MainActor in
                self?.isPlaying = player.timeControlStatus != .paused
                self?.updateNowPlaying()
            }
        }
        setUpRemoteCommands()
    }

    func play(_ queue: [Item], at index: Int) {
        self.queue = queue
        load(index)
    }

    func toggle() {
        guard current != nil else { return }
        if player.timeControlStatus == .paused { resume() } else { player.pause() }
    }

    func next() {
        if index + 1 < queue.count { load(index + 1) }
    }

    func previous() {
        if position > 3 || index == 0 { seek(to: 0) } else { load(index - 1) }
    }

    /// 決めた時間がたったら止める。バックグラウンド再生中もアプリは動き続けるので、そのまま待てる
    func startSleepTimer(minutes: Int) {
        sleepTask?.cancel()
        sleep = .at(.now.addingTimeInterval(Double(minutes) * 60))
        sleepTask = Task {
            try? await Task.sleep(for: .seconds(minutes * 60))
            guard !Task.isCancelled else { return }
            player.pause()
            sleep = nil
        }
    }

    func sleepAtEndOfTrack() {
        sleepTask?.cancel()
        sleep = .endOfTrack
    }

    func cancelSleep() {
        sleepTask?.cancel()
        sleep = nil
    }

    /// 曲の終わり。スリープタイマーが「この曲の終わりまで」なら、次の曲を出すだけで流さない
    private func trackEnded() {
        guard sleep == .endOfTrack else { return next() }
        sleep = nil
        if index + 1 < queue.count { load(index + 1, autoplay: false) }
    }

    func seek(to seconds: Double) {
        position = seconds
        player.seek(to: CMTime(seconds: seconds, preferredTimescale: 600)) { [weak self] _ in
            Task { @MainActor in self?.updateNowPlaying() }
        }
    }

    private func resume() {
        try? AVAudioSession.sharedInstance().setActive(true)
        player.play()
    }

    private func load(_ newIndex: Int, autoplay: Bool = true) {
        index = newIndex
        guard let item = current else { return }
        position = 0
        duration = 0
        artwork = nil
        let missing = item.url.isFileURL && !FileManager.default.fileExists(atPath: item.url.path(percentEncoded: false))
        player.replaceCurrentItem(with: AVPlayerItem(url: missing ? item.fallbackURL ?? item.url : item.url))
        if autoplay { resume() }
        updateNowPlaying()
        loadArtwork(for: item)
    }

    private func tick(_ time: CMTime) {
        position = time.seconds.isFinite ? time.seconds : 0
        if let seconds = player.currentItem?.duration.seconds, seconds.isFinite, seconds != duration {
            duration = seconds
            updateNowPlaying()
        }
    }

    private func updateNowPlaying() {
        guard let item = current else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: item.title,
            MPMediaItemPropertyArtist: item.artist,
            MPMediaItemPropertyPlaybackDuration: duration,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: player.currentTime().seconds,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        info[MPMediaItemPropertyArtwork] = artwork
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    private func loadArtwork(for item: Item) {
        guard let url = item.artworkURL else { return }
        Task {
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data),
                  current == item else { return }
            artwork = Self.makeArtwork(image)
            updateNowPlaying()
        }
    }

    // MPMediaItemArtwork はハンドラを任意のスレッドから呼ぶので MainActor に隔離しない
    nonisolated private static func makeArtwork(_ image: UIImage) -> MPMediaItemArtwork {
        MPMediaItemArtwork(boundsSize: image.size) { _ in image }
    }

    private func setUpRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in
            MainActor.assumeIsolated { self?.resume() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            MainActor.assumeIsolated { self?.player.pause() }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            MainActor.assumeIsolated { self?.toggle() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            MainActor.assumeIsolated { self?.next() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            MainActor.assumeIsolated { self?.previous() }
            return .success
        }
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let event = event as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }
            MainActor.assumeIsolated { self?.seek(to: event.positionTime) }
            return .success
        }
    }
}
