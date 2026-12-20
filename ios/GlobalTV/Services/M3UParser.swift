import Foundation

struct ParsedM3UEntry {
    let id: String
    let tvgId: String
    let name: String
    let title: String
    let logoURL: URL?
    let region: String
    let quality: String
    let flags: [String]
    let primaryGroup: String
    let groups: [String]
    let url: URL
    let rawURL: String
    let streamProtocol: StreamProtocol
    let protocolLabel: String
    let probeTs: Bool
    let requiresHeaders: Bool
}

enum M3UParser {
    private static let unsupportedSchemes: Set<String> = [
        "rtmp", "rtmps", "rtmpe", "rtmpt", "rtmpte", "rtmpts",
        "rtsp", "rtsps", "mms", "mmsh", "mmst", "udp", "rtp", "srt"
    ]

    private static let flagAliases: [String: String] = [
        "geo-blocked": "geo",
        "geo blocked": "geo",
        "geoblocked": "geo",
        "not 24/7": "not24",
        "not 24-7": "not24",
        "not24/7": "not24"
    ]

    static func fnv1aBase36(_ input: String) -> String {
        var hash: UInt32 = 0x811c9dc5
        for codeUnit in input.utf16 {
            hash ^= UInt32(codeUnit)
            hash = hash &* 0x01000193
        }
        return String(hash, radix: 36)
    }

    static func parse(text: String, region: String) -> [ParsedM3UEntry] {
        let lines = text.components(separatedBy: .newlines)
        var entries: [ParsedM3UEntry] = []

        var pendingExtinf: (attrs: [String: String], title: String)?
        var pendingRequiresHeaders = false

        for rawLine in lines {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty { continue }

            if line.uppercased().hasPrefix("#EXTM3U") {
                continue
            }
            if line.uppercased().hasPrefix("#EXTINF:") {
                pendingExtinf = parseExtinf(line)
                pendingRequiresHeaders = false
                continue
            }
            if line.uppercased().hasPrefix("#EXTVLCOPT:") || line.uppercased().hasPrefix("#KODIPROP:") {
                let upper = line.uppercased()
                if upper.contains("HTTP-USER-AGENT") || upper.contains("HTTP-REFERRER") || upper.contains("STREAMHEADER") {
                    pendingRequiresHeaders = true
                }
                continue
            }
            if line.hasPrefix("#") {
                continue
            }

            guard let extinf = pendingExtinf else { continue }
            pendingExtinf = nil

            guard let url = URL(string: line), let scheme = url.scheme?.lowercased(), !scheme.isEmpty else {
                continue
            }

            let parsedTitle = parseTitle(extinf.title)
            let rawGroup = extinf.attrs["group-title"] ?? ""
            var groups = rawGroup
                .split(separator: ";")
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty && $0.lowercased() != "undefined" }

            if groups.isEmpty {
                groups = [CategoryLabels.otherGroup]
            }

            let tvgId = extinf.attrs["tvg-id"] ?? ""
            let logoStr = extinf.attrs["tvg-logo"] ?? ""
            let logoURL = URL(string: logoStr)

            let requiresHeaders = pendingRequiresHeaders
                || !(extinf.attrs["http-user-agent"] ?? "").isEmpty
                || !(extinf.attrs["http-referrer"] ?? "").isEmpty
            pendingRequiresHeaders = false

            let protoInfo = detectProtocol(url: url, scheme: scheme)
            let identitySeed = "\(region)|\(tvgId)|\(line)"
            let id = "\(region)-\(fnv1aBase36(identitySeed))"

            entries.append(ParsedM3UEntry(
                id: id,
                tvgId: tvgId,
                name: parsedTitle.name.isEmpty ? (tvgId.isEmpty ? "未命名频道" : tvgId) : parsedTitle.name,
                title: extinf.title,
                logoURL: logoURL,
                region: region,
                quality: parsedTitle.quality,
                flags: parsedTitle.flags,
                primaryGroup: groups[0],
                groups: groups,
                url: url,
                rawURL: line,
                streamProtocol: protoInfo.protocol,
                protocolLabel: protoInfo.label,
                probeTs: protoInfo.probeTs,
                requiresHeaders: requiresHeaders
            ))
        }

        return entries
    }

    private static func parseExtinf(_ line: String) -> (attrs: [String: String], title: String) {
        let body: String
        if let range = line.range(of: "#EXTINF:", options: [.caseInsensitive, .anchored]) {
            body = String(line[range.upperBound...])
        } else {
            body = line
        }

        var quote: Character? = nil
        var separatorIndex: String.Index? = nil
        for idx in body.indices {
            let ch = body[idx]
            if (ch == "\"" || ch == "'") && (quote == nil || quote == ch) {
                quote = (quote == nil) ? ch : nil
            } else if ch == "," && quote == nil {
                separatorIndex = idx
                break
            }
        }

        let attrPart = separatorIndex.map { String(body[..<$0]) } ?? body
        let title = separatorIndex.map { String(body[body.index(after: $0)...]).trimmingCharacters(in: .whitespaces) } ?? ""

        var attrs: [String: String] = [:]
        let pattern = #"([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s]+))"#
        if let regex = try? NSRegularExpression(pattern: pattern) {
            let nsRange = NSRange(attrPart.startIndex..., in: attrPart)
            for match in regex.matches(in: attrPart, range: nsRange) {
                guard let keyRange = Range(match.range(at: 1), in: attrPart) else { continue }
                let key = attrPart[keyRange].lowercased()
                let valueRange = [2, 3, 4]
                    .compactMap { Range(match.range(at: $0), in: attrPart) }
                    .first
                let value = valueRange.map { String(attrPart[$0]).trimmingCharacters(in: .whitespaces) } ?? ""
                attrs[key] = value
            }
        }

        return (attrs, title)
    }

    private static func parseTitle(_ rawTitle: String) -> (name: String, quality: String, flags: [String]) {
        var name = rawTitle.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespaces)
        var quality = ""
        var flags: [String] = []
        var changed = true

        while changed && !name.isEmpty {
            changed = false
            if let bracketRegex = try? NSRegularExpression(pattern: #"\s*\[([^\]]+)\]\s*$"#),
               let match = bracketRegex.firstMatch(in: name, range: NSRange(name.startIndex..., in: name)),
               let innerRange = Range(match.range(at: 1), in: name),
               let fullRange = Range(match.range(at: 0), in: name) {
                let tokens = name[innerRange]
                    .split(separator: ";")
                    .map { $0.trimmingCharacters(in: .whitespaces).lowercased() }
                    .filter { !$0.isEmpty }
                let mapped = tokens.compactMap { flagAliases[$0] }
                if !tokens.isEmpty && mapped.count == tokens.count {
                    for f in mapped where !flags.contains(f) {
                        flags.append(f)
                    }
                    name = String(name[..<fullRange.lowerBound]).trimmingCharacters(in: .whitespaces)
                    changed = true
                    continue
                }
            }

            if quality.isEmpty,
               let qualityRegex = try? NSRegularExpression(pattern: #"\s*\((\d{3,4}[pi]|4K|UHD|HD|SD)\)\s*$"#, options: .caseInsensitive),
               let match = qualityRegex.firstMatch(in: name, range: NSRange(name.startIndex..., in: name)),
               let qRange = Range(match.range(at: 1), in: name),
               let fullRange = Range(match.range(at: 0), in: name) {
                quality = String(name[qRange])
                name = String(name[..<fullRange.lowerBound]).trimmingCharacters(in: .whitespaces)
                changed = true
            }
        }

        return (name, quality, flags)
    }

    private static func detectProtocol(url: URL, scheme: String) -> (`protocol`: StreamProtocol, label: String, probeTs: Bool) {
        if unsupportedSchemes.contains(scheme) {
            return (.unsupported, scheme.uppercased(), false)
        }
        if scheme != "http" && scheme != "https" {
            return (.unsupported, scheme.uppercased(), false)
        }

        let lower = url.absoluteString.lowercased()
        let extRegex = try? NSRegularExpression(pattern: #"\.(m3u8|mpd|m2ts|ts|flv|mp4|m4v|webm|mov|ogv)(?=$|[?#&/=;])"#, options: .caseInsensitive)
        if let match = extRegex?.firstMatch(in: lower, range: NSRange(lower.startIndex..., in: lower)),
           let extRange = Range(match.range(at: 1), in: lower) {
            let ext = String(lower[extRange])
            switch ext {
            case "m3u8": return (.hls, "HLS", false)
            case "mpd": return (.dash, "DASH", false)
            case "ts", "m2ts": return (.mpegts, "MPEG-TS", false)
            case "flv": return (.flv, "FLV", false)
            case "mp4", "m4v", "webm", "mov", "ogv": return (.native, ext.uppercased(), false)
            default: break
            }
        }

        return (.hls, "HLS/TS", true)
    }
}
