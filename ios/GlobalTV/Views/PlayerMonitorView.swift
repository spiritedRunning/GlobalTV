import AVKit
import SwiftUI

struct AVPlayerContainerView: UIViewControllerRepresentable {
    let player: AVPlayer

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.showsPlaybackControls = true
        controller.allowsPictureInPicturePlayback = true
        controller.videoGravity = .resizeAspect
        return controller
    }

    func updateUIViewController(_ uiViewController: AVPlayerViewController, context: Context) {
        if uiViewController.player !== player {
            uiViewController.player = player
        }
    }
}

struct PlayerMonitorView: View {
    @ObservedObject var controller: LivePlayerController
    @State private var copiedURL = false

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                SignalDeskTheme.bgDeep

                if controller.currentChannel != nil {
                    AVPlayerContainerView(player: controller.player)
                }

                overlayView
            }
            .aspectRatio(16 / 9, contentMode: .fit)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(SignalDeskTheme.lineStrong, lineWidth: 1)
            )

            readoutBar
        }
    }

    @ViewBuilder
    private var overlayView: some View {
        switch controller.state {
        case .idle:
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text("STANDBY · 待选")
                        .font(.system(size: 11, weight: .semibold, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.muted)
                    Spacer()
                    Text("CH —")
                        .font(.system(size: 11, weight: .medium, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.muted2)
                }
                Spacer()
                Text("选一路信号，开始收看。")
                    .font(.title3.weight(.bold))
                    .foregroundStyle(SignalDeskTheme.ink)
                Text("从精选清单或频道目录挑一个频道。连接成功之前，这块屏幕会保持占位。")
                    .font(.caption)
                    .foregroundStyle(SignalDeskTheme.muted)
                Spacer()
                HStack {
                    signalBars(activeCount: 0)
                    Spacer()
                    Text("MONITOR A · NO FEED")
                        .font(.system(size: 10, weight: .medium, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.muted2)
                }
            }
            .padding(18)
            .background(SignalDeskTheme.bgDeep.opacity(0.92))

        case .connecting(let idx, let total):
            VStack(spacing: 10) {
                ProgressView()
                    .tint(SignalDeskTheme.onAir)
                Text("正在连接信号源 \(idx + 1)/\(total)…")
                    .font(.system(size: 12, weight: .medium, design: .monospaced))
                    .foregroundStyle(SignalDeskTheme.ink)
            }
            .padding(16)
            .background(SignalDeskTheme.bgDeep.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))

        case .buffering(let idx, let total):
            VStack {
                HStack {
                    Spacer()
                    HStack(spacing: 6) {
                        ProgressView()
                            .scaleEffect(0.75)
                            .tint(SignalDeskTheme.warn)
                        Text("缓冲中 \(idx + 1)/\(total)")
                            .font(.system(size: 11, weight: .medium, design: .monospaced))
                            .foregroundStyle(SignalDeskTheme.ink)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(SignalDeskTheme.surface2.opacity(0.9), in: Capsule())
                }
                Spacer()
            }
            .padding(12)

        case .error(let message):
            VStack(spacing: 12) {
                Image(systemName: "antenna.radiowaves.left.and.right.slash")
                    .font(.system(size: 28))
                    .foregroundStyle(SignalDeskTheme.onAir)
                Text("信号无法连接")
                    .font(.headline)
                    .foregroundStyle(SignalDeskTheme.ink)
                Text(message)
                    .font(.caption)
                    .foregroundStyle(SignalDeskTheme.muted)
                    .multilineTextAlignment(.center)
                    .lineLimit(3)
                HStack(spacing: 12) {
                    Button("重试") {
                        controller.retry()
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(SignalDeskTheme.onAir)

                    if let ch = controller.currentChannel, ch.sources.count > 1 {
                        Button("切换备用源") {
                            controller.nextSource()
                        }
                        .buttonStyle(.bordered)
                        .tint(SignalDeskTheme.ink)
                    }
                }
            }
            .padding(20)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(SignalDeskTheme.bgDeep.opacity(0.92))

        case .ready, .playing:
            EmptyView()
        }
    }

    private var readoutBar: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Circle()
                    .fill(statusDotColor)
                    .frame(width: 8, height: 8)
                Text(controller.state.badgeText)
                    .font(.system(size: 11, weight: .semibold, design: .monospaced))
                    .foregroundStyle(SignalDeskTheme.muted)
                Spacer()
                if let ch = controller.currentChannel, ch.sources.count > 1 {
                    Text("源 \(controller.currentSourceIndex + 1)/\(ch.sources.count)")
                        .font(.system(size: 11, weight: .medium, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.ok)
                }
            }

            Text(controller.currentChannel?.name ?? "尚未选台")
                .font(.title3.weight(.bold))
                .foregroundStyle(SignalDeskTheme.ink)
                .lineLimit(1)

            if let ch = controller.currentChannel {
                HStack(spacing: 8) {
                    Text(ch.regionLabel)
                    Text("·")
                    Text(CategoryLabels.label(for: ch.primaryGroup))
                    if !ch.quality.isEmpty {
                        Text("·")
                        Text(ch.quality)
                    }
                    Text("·")
                    Text(ch.displayProtocol)
                }
                .font(.caption)
                .foregroundStyle(SignalDeskTheme.muted)

                HStack(spacing: 10) {
                    Button {
                        controller.retry()
                    } label: {
                        Label("重连", systemImage: "arrow.clockwise")
                            .font(.caption.weight(.medium))
                    }
                    .buttonStyle(.bordered)
                    .tint(SignalDeskTheme.ink)

                    if ch.sources.count > 1 {
                        Button {
                            controller.nextSource()
                        } label: {
                            Label("切源", systemImage: "arrow.triangle.2.circlepath")
                                .font(.caption.weight(.medium))
                        }
                        .buttonStyle(.bordered)
                        .tint(SignalDeskTheme.ok)
                    }

                    Button {
                        UIPasteboard.general.string = ch.sources[controller.currentSourceIndex].rawURL
                        copiedURL = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) {
                            copiedURL = false
                        }
                    } label: {
                        Label(copiedURL ? "已复制" : "复制地址", systemImage: copiedURL ? "checkmark" : "doc.on.doc")
                            .font(.caption.weight(.medium))
                    }
                    .buttonStyle(.bordered)
                    .tint(SignalDeskTheme.muted)

                    Spacer()

                    Button {
                        controller.stop()
                    } label: {
                        Image(systemName: "stop.fill")
                            .font(.caption)
                    }
                    .buttonStyle(.bordered)
                    .tint(SignalDeskTheme.onAir)
                }
            } else {
                Text("从精选清单或频道目录挑一个频道。")
                    .font(.caption)
                    .foregroundStyle(SignalDeskTheme.muted)
            }
        }
        .padding(16)
        .background(SignalDeskTheme.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .stroke(SignalDeskTheme.line, lineWidth: 1)
        )
        .padding(.top, 10)
    }

    private var statusDotColor: Color {
        switch controller.state {
        case .idle: return SignalDeskTheme.muted2
        case .ready: return SignalDeskTheme.ink
        case .connecting, .buffering: return SignalDeskTheme.warn
        case .playing: return SignalDeskTheme.ok
        case .error: return SignalDeskTheme.onAir
        }
    }

    private func signalBars(activeCount: Int) -> some View {
        HStack(alignment: .bottom, spacing: 3) {
            ForEach(0..<5, id: \.self) { idx in
                RoundedRectangle(cornerRadius: 1)
                    .fill(idx < activeCount ? SignalDeskTheme.ok : SignalDeskTheme.surface3)
                    .frame(width: 3, height: CGFloat(4 + idx * 3))
            }
        }
    }
}
