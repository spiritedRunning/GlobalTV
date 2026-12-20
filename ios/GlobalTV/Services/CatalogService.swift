import Foundation

struct CatalogResult {
    let config: SiteConfig
    let allChannels: [ChannelItem]
    let featuredChannels: [ChannelItem]
    let groups: [String]
    let loadIssues: [String]
}

final class CatalogService {
    static let baseURL = URL(string: "https://stevenspage.github.io/globaltvstation/")!

    private let session: URLSession

    init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 15
        config.timeoutIntervalForResource = 30
        self.session = URLSession(configuration: config)
    }

    func loadCatalog() async throws -> CatalogResult {
        let siteConfig = try await loadSiteConfig()

        var allEntries: [(entry: ParsedM3UEntry, region: RegionConfig, order: Int)] = []
        var loadIssues: [String] = []

        await withTaskGroup(of: (Int, RegionConfig, Result<[ParsedM3UEntry], Error>).self) { group in
            for (index, region) in siteConfig.regions.enumerated() {
                group.addTask {
                    do {
                        let text = try await self.loadTextResource(relativePath: region.file)
                        let parsed = M3UParser.parse(text: text, region: region.code)
                        return (index, region, .success(parsed))
                    } catch {
                        return (index, region, .failure(error))
                    }
                }
            }

            var collected: [(Int, RegionConfig, [ParsedM3UEntry])] = []
            for await (index, region, result) in group {
                switch result {
                case .success(let entries):
                    collected.append((index, region, entries))
                case .failure:
                    loadIssues.append("\(region.label) (\(region.code)) 播放列表加载失败")
                }
            }
            collected.sort { $0.0 < $1.0 }
            for (order, region, entries) in collected {
                for entry in entries {
                    allEntries.append((entry, region, order))
                }
            }
        }

        return buildCatalog(entries: allEntries, config: siteConfig, loadIssues: loadIssues)
    }

    private func loadSiteConfig() async throws -> SiteConfig {
        let data = try await loadDataResource(relativePath: "data/site.json")
        return try JSONDecoder().decode(SiteConfig.self, from: data)
    }

    private func loadTextResource(relativePath: String) async throws -> String {
        let data = try await loadDataResource(relativePath: relativePath)
        return String(data: data, encoding: .utf8) ?? ""
    }

    private func loadDataResource(relativePath: String) async throws -> Data {
        let remoteURL = Self.baseURL.appendingPathComponent(relativePath)
        var request = URLRequest(url: remoteURL)
        request.timeoutInterval = 8
        if let (data, response) = try? await session.data(for: request),
           let http = response as? HTTPURLResponse,
           (200..<300).contains(http.statusCode),
           !data.isEmpty {
            return data
        }

        if let base = Bundle.main.resourceURL {
            for candidate in [
                base.appendingPathComponent("BundledFeeds").appendingPathComponent(relativePath),
                base.appendingPathComponent(relativePath)
            ] {
                if let localData = try? Data(contentsOf: candidate), !localData.isEmpty {
                    return localData
                }
            }
        }

        throw URLError(.cannotLoadFromNetwork)
    }

    func checkAvailability(for channel: ChannelItem) async -> AvailabilityStatus {
        let source = channel.primarySource
        if !source.isPlayableOnIOS || source.requiresHeaders {
            return .invalid
        }

        var request = URLRequest(url: source.url)
        request.timeoutInterval = 6
        request.httpMethod = "GET"
        request.setValue("bytes=0-1023", forHTTPHeaderField: "Range")

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse else { return .error }
            guard (200..<400).contains(http.statusCode) else { return .broken }

            let contentType = (http.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
            if contentType.contains("text/html") {
                return .broken
            }
            if let text = String(data: data.prefix(512), encoding: .utf8) {
                if text.contains("#EXTM3U") || text.contains("#EXT-X-") {
                    return .ok
                }
                if text.lowercased().contains("<html") || text.lowercased().contains("<!doctype html") {
                    return .broken
                }
            }
            if contentType.contains("mpegurl") || contentType.contains("video/") || contentType.contains("application/octet-stream") {
                return .ok
            }
            return .ok
        } catch {
            return .broken
        }
    }

    private func buildCatalog(
        entries: [(entry: ParsedM3UEntry, region: RegionConfig, order: Int)],
        config: SiteConfig,
        loadIssues: [String]
    ) -> CatalogResult {
        // Match featured IDs (exact tvg-id first, then base-id fallback)
        var featuredRankByEntryId: [String: Int] = [:]
        var matchedEntryIds = Set<String>()
        var seenFeatured = Set<String>()
        let uniqueFeatured = config.featured
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty && seenFeatured.insert($0).inserted }

        for (rank, featuredId) in uniqueFeatured.enumerated() {
            let target = featuredId.lowercased()
            if let exact = entries.first(where: { !matchedEntryIds.contains($0.entry.id) && $0.entry.tvgId.lowercased() == target }) {
                matchedEntryIds.insert(exact.entry.id)
                featuredRankByEntryId[exact.entry.id] = rank
                continue
            }
            let targetBase = baseId(of: featuredId)
            if !targetBase.isEmpty,
               let fallback = entries.first(where: { !matchedEntryIds.contains($0.entry.id) && baseId(of: $0.entry.tvgId) == targetBase }) {
                matchedEntryIds.insert(fallback.entry.id)
                featuredRankByEntryId[fallback.entry.id] = rank
            }
        }

        // Group entries by baseId (empty tvgId stays separate)
        var grouped: [String: [(entry: ParsedM3UEntry, region: RegionConfig, order: Int)]] = [:]
        var groupOrder: [String] = []

        for item in entries {
            let bId = baseId(of: item.entry.tvgId)
            let key = bId.isEmpty ? "single:\(item.entry.id)" : "\(item.region.code):\(bId)"
            if grouped[key] == nil {
                groupOrder.append(key)
                grouped[key] = []
            }
            grouped[key]?.append(item)
        }

        var channels: [ChannelItem] = []
        var groupSet = Set<String>()

        for key in groupOrder {
            guard let items = grouped[key], !items.isEmpty else { continue }

            // Prefer featured entry or first entry as primary
            let sortedItems = items.sorted { lhs, rhs in
                let lRank = featuredRankByEntryId[lhs.entry.id] ?? Int.max
                let rRank = featuredRankByEntryId[rhs.entry.id] ?? Int.max
                if lRank != rRank { return lRank < rRank }
                return false
            }

            let primary = sortedItems[0]
            var seenURLs = Set<String>()
            var sources: [StreamSource] = []

            for item in sortedItems {
                guard seenURLs.insert(item.entry.rawURL).inserted else { continue }
                sources.append(StreamSource(
                    id: item.entry.id,
                    url: item.entry.url,
                    rawURL: item.entry.rawURL,
                    tvgId: item.entry.tvgId,
                    region: item.region.code,
                    regionLabel: item.region.label,
                    name: item.entry.name,
                    quality: item.entry.quality,
                    flags: item.entry.flags,
                    streamProtocol: item.entry.streamProtocol,
                    protocolLabel: item.entry.protocolLabel,
                    probeTs: item.entry.probeTs,
                    requiresHeaders: item.entry.requiresHeaders,
                    primaryGroup: item.entry.primaryGroup,
                    groups: item.entry.groups,
                    title: item.entry.title
                ))
            }

            let allGroups = Array(Set(sortedItems.flatMap { $0.entry.groups }))
            for g in allGroups { groupSet.insert(g) }

            let allFlags = Array(Set(sortedItems.flatMap { $0.entry.flags }))
            let bestLogo = sortedItems.compactMap { $0.entry.logoURL }.first
            let bestRank = sortedItems.compactMap { featuredRankByEntryId[$0.entry.id] }.min()

            let searchParts: [String] = [
                primary.entry.name,
                primary.entry.tvgId,
                primary.region.code,
                primary.region.label,
                primary.region.en,
                primary.entry.quality,
                primary.entry.protocolLabel
            ] + allGroups + allGroups.map { CategoryLabels.label(for: $0) }
              + allFlags.map { CategoryLabels.flagLabel(for: $0) }

            let searchText = searchParts
                .joined(separator: " ")
                .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
                .lowercased()

            channels.append(ChannelItem(
                id: primary.entry.id,
                tvgId: primary.entry.tvgId,
                baseId: baseId(of: primary.entry.tvgId),
                name: primary.entry.name,
                logoURL: bestLogo,
                region: primary.region.code,
                regionLabel: primary.region.label,
                regionEn: primary.region.en,
                regionOrder: primary.order,
                primaryGroup: primary.entry.primaryGroup,
                groups: allGroups,
                quality: primary.entry.quality,
                flags: allFlags,
                sources: sources,
                featuredRank: bestRank,
                searchText: searchText
            ))
        }

        channels.sort { lhs, rhs in
            let lFeat = lhs.featuredRank ?? Int.max
            let rFeat = rhs.featuredRank ?? Int.max
            if lFeat != rFeat { return lFeat < rFeat }
            if lhs.regionOrder != rhs.regionOrder { return lhs.regionOrder < rhs.regionOrder }
            return lhs.name.localizedCaseInsensitiveCompare(rhs.name) == .orderedAscending
        }

        let featured = channels
            .filter { $0.featuredRank != nil }
            .sorted { ($0.featuredRank ?? Int.max) < ($1.featuredRank ?? Int.max) }

        let sortedGroups = groupSet.sorted {
            CategoryLabels.label(for: $0).localizedCompare(CategoryLabels.label(for: $1)) == .orderedAscending
        }

        return CatalogResult(
            config: config,
            allChannels: channels,
            featuredChannels: featured,
            groups: sortedGroups,
            loadIssues: loadIssues
        )
    }

    private func baseId(of tvgId: String) -> String {
        tvgId.trimmingCharacters(in: .whitespacesAndNewlines)
            .split(separator: "@", maxSplits: 1)
            .first
            .map { String($0).lowercased() } ?? ""
    }
}
