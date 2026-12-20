import SwiftUI

struct ChannelCardView: View {
    let channel: ChannelItem
    let isSelected: Bool
    let availability: AvailabilityStatus?
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .top, spacing: 10) {
                    logoView

                    VStack(alignment: .leading, spacing: 3) {
                        Text(channel.name)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(SignalDeskTheme.ink)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        Text("\(channel.regionLabel) · \(CategoryLabels.label(for: channel.primaryGroup))")
                            .font(.caption2)
                            .foregroundStyle(SignalDeskTheme.muted)
                            .lineLimit(1)
                    }

                    Spacer(minLength: 0)
                }

                HStack(spacing: 6) {
                    if !channel.quality.isEmpty {
                        badge(channel.quality, bg: SignalDeskTheme.surface3, fg: SignalDeskTheme.ink)
                    }
                    if channel.hasNonDefaultProtocol {
                        badge(channel.displayProtocol, bg: SignalDeskTheme.surface3, fg: SignalDeskTheme.warn)
                    }
                    if channel.sources.count > 1 {
                        badge("\(channel.sources.count) 路", bg: SignalDeskTheme.surface3, fg: SignalDeskTheme.muted)
                    }
                    if let status = availability, status != .unknown {
                        badge(status.shortLabel, bg: availabilityColor(status).opacity(0.18), fg: availabilityColor(status))
                    }
                    Spacer()
                    if isSelected {
                        Text("ON AIR")
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .foregroundStyle(SignalDeskTheme.onAir)
                    }
                }
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                isSelected ? SignalDeskTheme.surface2 : SignalDeskTheme.surface,
                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(isSelected ? SignalDeskTheme.onAir : SignalDeskTheme.line, lineWidth: isSelected ? 1.5 : 1)
            )
        }
        .buttonStyle(.plain)
    }

    private var logoView: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(SignalDeskTheme.plate)
                .frame(width: 44, height: 32)

            if let logoURL = channel.logoURL {
                AsyncImage(url: logoURL) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFit()
                            .padding(4)
                    default:
                        monogram
                    }
                }
                .frame(width: 44, height: 32)
            } else {
                monogram
            }
        }
    }

    private var monogram: some View {
        Text(String(channel.name.prefix(2)).uppercased())
            .font(.system(size: 11, weight: .bold, design: .monospaced))
            .foregroundStyle(SignalDeskTheme.plateInk)
    }

    private func badge(_ text: String, bg: Color, fg: Color) -> some View {
        Text(text)
            .font(.system(size: 10, weight: .medium, design: .monospaced))
            .foregroundStyle(fg)
            .padding(.horizontal, 6)
            .padding(.vertical, 3)
            .background(bg, in: RoundedRectangle(cornerRadius: 5, style: .continuous))
    }

    private func availabilityColor(_ status: AvailabilityStatus) -> Color {
        switch status {
        case .ok: return SignalDeskTheme.ok
        case .broken, .invalid, .error: return SignalDeskTheme.onAir
        case .running, .queued: return SignalDeskTheme.warn
        case .unknown: return SignalDeskTheme.muted
        }
    }
}
