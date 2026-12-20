import AVFoundation
import Combine
import Foundation

@MainActor
final class LivePlayerController: ObservableObject {
    @Published private(set) var player = AVPlayer()
    @Published private(set) var state: PlayerState = .idle
    @Published private(set) var currentChannel: ChannelItem?
    @Published private(set) var currentSourceIndex: Int = 0
    @Published var isMuted: Bool = false {
        didSet { player.isMuted = isMuted }
    }

    private var statusObservation: NSKeyValueObservation?
    private var timeControlObservation: NSKeyValueObservation?
    private var failedNotificationObserver: NSObjectProtocol?

    init() {
        configureAudioSession()
        observeTimeControl()
    }

    deinit {
        statusObservation?.invalidate()
        timeControlObservation?.invalidate()
        if let obs = failedNotificationObserver {
            NotificationCenter.default.removeObserver(obs)
        }
    }

    func play(channel: ChannelItem, sourceIndex: Int = 0) {
        currentChannel = channel
        guard !channel.sources.isEmpty else {
            state = .error("该频道没有可用播放源")
            return
        }

        let safeIndex = max(0, min(sourceIndex, channel.sources.count - 1))
        currentSourceIndex = safeIndex
        let source = channel.sources[safeIndex]

        if !source.isPlayableOnIOS {
            attemptFailoverOrError(reason: "iOS 原生播放器不支持 \(source.protocolLabel) 协议")
            return
        }

        state = .connecting(sourceIndex: safeIndex, totalSources: channel.sources.count)

        let item = AVPlayerItem(url: source.url)
        observeItem(item, channel: channel, sourceIndex: safeIndex)
        player.replaceCurrentItem(with: item)
        player.isMuted = isMuted
        player.play()
    }

    func retry() {
        guard let channel = currentChannel else { return }
        play(channel: channel, sourceIndex: currentSourceIndex)
    }

    func nextSource() {
        guard let channel = currentChannel, channel.sources.count > 1 else { return }
        let next = (currentSourceIndex + 1) % channel.sources.count
        play(channel: channel, sourceIndex: next)
    }

    func stop() {
        statusObservation?.invalidate()
        statusObservation = nil
        player.pause()
        player.replaceCurrentItem(with: nil)
        currentChannel = nil
        currentSourceIndex = 0
        state = .idle
    }

    private func configureAudioSession() {
        #if os(iOS)
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
            try AVAudioSession.sharedInstance().setActive(true)
        } catch {
            // Best-effort audio session setup
        }
        #endif
    }

    private func observeTimeControl() {
        timeControlObservation = player.observe(\.timeControlStatus, options: [.new]) { [weak self] player, _ in
            Task { @MainActor [weak self] in
                guard let self, let channel = self.currentChannel else { return }
                let total = channel.sources.count
                switch player.timeControlStatus {
                case .playing:
                    self.state = .playing(sourceIndex: self.currentSourceIndex, totalSources: total)
                case .waitingToPlayAtSpecifiedRate:
                    if case .playing = self.state {
                        self.state = .buffering(sourceIndex: self.currentSourceIndex, totalSources: total)
                    } else if case .connecting = self.state {
                        break
                    } else {
                        self.state = .buffering(sourceIndex: self.currentSourceIndex, totalSources: total)
                    }
                case .paused:
                    break
                @unknown default:
                    break
                }
            }
        }
    }

    private func observeItem(_ item: AVPlayerItem, channel: ChannelItem, sourceIndex: Int) {
        statusObservation?.invalidate()
        if let obs = failedNotificationObserver {
            NotificationCenter.default.removeObserver(obs)
        }

        statusObservation = item.observe(\.status, options: [.new]) { [weak self] item, _ in
            Task { @MainActor [weak self] in
                guard let self, self.currentChannel?.id == channel.id, self.currentSourceIndex == sourceIndex else { return }
                if item.status == .failed {
                    let msg = item.error?.localizedDescription ?? "无法连接到直播流"
                    self.attemptFailoverOrError(reason: msg)
                }
            }
        }

        failedNotificationObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemFailedToPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] note in
            Task { @MainActor [weak self] in
                guard let self, self.currentChannel?.id == channel.id, self.currentSourceIndex == sourceIndex else { return }
                let err = note.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? NSError
                self.attemptFailoverOrError(reason: err?.localizedDescription ?? "播放中断")
            }
        }
    }

    private func attemptFailoverOrError(reason: String) {
        guard let channel = currentChannel else {
            state = .error(reason)
            return
        }
        let nextIndex = currentSourceIndex + 1
        if nextIndex < channel.sources.count {
            play(channel: channel, sourceIndex: nextIndex)
        } else {
            state = .error("所有信号源均无法连接（\(reason)）")
        }
    }
}
