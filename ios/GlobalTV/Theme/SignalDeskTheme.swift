import SwiftUI

enum SignalDeskTheme {
    static let bg = Color(hex: 0x090B0E)
    static let bgDeep = Color(hex: 0x06080A)
    static let surface = Color(hex: 0x11151A)
    static let surface2 = Color(hex: 0x171C23)
    static let surface3 = Color(hex: 0x202731)

    static let line = Color(red: 242/255, green: 238/255, blue: 228/255, opacity: 0.10)
    static let lineStrong = Color(red: 242/255, green: 238/255, blue: 228/255, opacity: 0.19)

    static let ink = Color(hex: 0xF2EEE4)
    static let muted = Color(hex: 0x9AA1AA)
    static let muted2 = Color(hex: 0x7E8792)

    static let plate = Color(hex: 0xE8E1D2)
    static let plateInk = Color(hex: 0x15181C)
    static let plateMuted = Color(hex: 0x776E61)

    static let onAir = Color(hex: 0xFF4D38)
    static let ok = Color(hex: 0x83D9A8)
    static let warn = Color(hex: 0xF2B84B)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}
