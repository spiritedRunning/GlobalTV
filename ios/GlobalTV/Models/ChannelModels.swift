import Foundation

struct SiteConfig: Codable {
    let brand: BrandConfig
    let regions: [RegionConfig]
    let featured: [String]

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.brand = (try? container.decode(BrandConfig.self, forKey: .brand))
            ?? BrandConfig(name: "SIGNAL DESK", label: "世界信号台", tagline: "把世界，调到眼前。")
        self.regions = (try? container.decode([RegionConfig].self, forKey: .regions)) ?? []
        self.featured = (try? container.decode([String].self, forKey: .featured)) ?? []
    }
}

struct BrandConfig: Codable {
    let name: String
    let label: String
    let tagline: String
}

struct RegionConfig: Codable, Identifiable, Hashable {
    let code: String
    let label: String
    let en: String
    let file: String

    var id: String { code }
}

enum StreamProtocol: String, Hashable {
    case hls
    case dash
    case mpegts
    case flv
    case native
    case unsupported

    var displayLabel: String {
        switch self {
        case .hls: return "HLS"
        case .dash: return "DASH"
        case .mpegts: return "MPEG-TS"
        case .flv: return "FLV"
        case .native: return "MP4"
        case .unsupported: return "UNSUPPORTED"
        }
    }
}

struct StreamSource: Identifiable, Hashable {
    let id: String
    let url: URL
    let rawURL: String
    let tvgId: String
    let region: String
    let regionLabel: String
    let name: String
    let quality: String
    let flags: [String]
    let streamProtocol: StreamProtocol
    let protocolLabel: String
    let probeTs: Bool
    let requiresHeaders: Bool
    let primaryGroup: String
    let groups: [String]
    let title: String

    var isPlayableOnIOS: Bool {
        streamProtocol == .hls || streamProtocol == .native
    }
}

struct ChannelItem: Identifiable, Hashable {
    let id: String
    let tvgId: String
    let baseId: String
    let name: String
    let logoURL: URL?
    let region: String
    let regionLabel: String
    let regionEn: String
    let regionOrder: Int
    let primaryGroup: String
    let groups: [String]
    let quality: String
    let flags: [String]
    let sources: [StreamSource]
    let featuredRank: Int?
    let searchText: String

    var primarySource: StreamSource { sources[0] }
    var isFeatured: Bool { featuredRank != nil }

    var displayProtocol: String {
        let first = primarySource
        if first.probeTs { return "HLS/TS" }
        return first.protocolLabel
    }

    var hasNonDefaultProtocol: Bool {
        primarySource.streamProtocol != .hls || primarySource.probeTs
    }
}

enum PlayerState: Equatable {
    case idle
    case ready
    case connecting(sourceIndex: Int, totalSources: Int)
    case playing(sourceIndex: Int, totalSources: Int)
    case buffering(sourceIndex: Int, totalSources: Int)
    case error(String)

    var badgeText: String {
        switch self {
        case .idle: return "STANDBY · 待选"
        case .ready: return "READY · 已选台"
        case .connecting: return "TUNING · 正在连接"
        case .playing: return "ON AIR · 已连接"
        case .buffering: return "BUFFERING · 缓冲中"
        case .error: return "OFF AIR · 无法播放"
        }
    }

    var isActive: Bool {
        switch self {
        case .playing, .buffering, .connecting: return true
        default: return false
        }
    }
}

enum AvailabilityStatus: String, Equatable {
    case unknown
    case queued
    case running
    case ok
    case broken
    case invalid
    case error

    var shortLabel: String {
        switch self {
        case .unknown: return "未确认"
        case .queued: return "排队"
        case .running: return "检测中"
        case .ok: return "可访问"
        case .broken: return "已失效"
        case .invalid: return "无法播放"
        case .error: return "出错"
        }
    }
}

enum CategoryLabels {
    static let otherGroup = "其他"

    private static let map: [String: String] = [
        "News": "新闻",
        "General": "综合",
        "Sports": "体育",
        "Business": "商业",
        "Documentary": "纪实",
        "Movies": "电影",
        "Series": "剧集",
        "Classic": "经典",
        "Comedy": "喜剧",
        "Entertainment": "娱乐",
        "Family": "家庭",
        "Animation": "动画",
        "Kids": "少儿",
        "Science": "科学",
        "Education": "教育",
        "Music": "音乐",
        "Travel": "旅游",
        "Lifestyle": "生活",
        "Cooking": "美食",
        "Outdoor": "户外",
        "Auto": "汽车",
        "Culture": "文化",
        "Religious": "宗教",
        "Weather": "天气",
        "Shop": "购物",
        "Relax": "休闲",
        "History": "历史",
        "Nature": "自然",
        "Fashion": "时尚",
        "Food": "美食",
        "BusinessNews": "财经新闻"
    ]

    static func label(for raw: String) -> String {
        if raw.isEmpty || raw.lowercased() == "undefined" {
            return otherGroup
        }
        return map[raw] ?? raw
    }

    static func choiceLabel(for raw: String) -> String {
        let zh = label(for: raw)
        if raw.isEmpty || raw.lowercased() == "undefined" || map[raw] == nil || raw == otherGroup {
            return zh
        }
        return "\(zh) \(raw)"
    }

    static func flagLabel(for flag: String) -> String {
        switch flag {
        case "geo": return "地区限制"
        case "not24": return "非全天"
        default: return flag
        }
    }
}
