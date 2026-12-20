import Combine
import Foundation
import SwiftUI

@MainActor
final class SignalDeskViewModel: ObservableObject {
    static let pageSize = 48

    @Published private(set) var isLoading = true
    @Published private(set) var loadError: String?
    @Published private(set) var loadIssues: [String] = []

    @Published private(set) var brand = BrandConfig(name: "SIGNAL DESK", label: "世界信号台", tagline: "把世界，调到眼前。")
    @Published private(set) var regions: [RegionConfig] = []
    @Published private(set) var groups: [String] = []
    @Published private(set) var allChannels: [ChannelItem] = []
    @Published private(set) var featuredChannels: [ChannelItem] = []

    @Published var selectedRegion: String = "" {
        didSet { resetLimit() }
    }
    @Published var selectedGroup: String = "" {
        didSet { resetLimit() }
    }
    @Published var searchText: String = "" {
        didSet { resetLimit() }
    }

    @Published private(set) var visibleLimit: Int = SignalDeskViewModel.pageSize
    @Published private(set) var availability: [String: AvailabilityStatus] = [:]
    @Published private(set) var isCheckingVisible = false
    @Published private(set) var checkProgressText: String = ""

    @Published private(set) var localTimeText: String = "--:--:--"
    @Published private(set) var utcTimeText: String = "--:--:--"

    let playerController = LivePlayerController()
    private let catalogService = CatalogService()
    private var checkTask: Task<Void, Never>?
    private var clockTask: Task<Void, Never>?
    private var pendingDeepLinkChannelId: String?

    init() {
        startClock()
    }

    deinit {
        checkTask?.cancel()
        clockTask?.cancel()
    }

    var filteredChannels: [ChannelItem] {
        let query = searchText
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .lowercased()

        return allChannels.filter { ch in
            if !selectedRegion.isEmpty && ch.region != selectedRegion {
                return false
            }
            if !selectedGroup.isEmpty && !ch.groups.contains(selectedGroup) {
                return false
            }
            if !query.isEmpty && !ch.searchText.contains(query) {
                return false
            }
            return true
        }
    }

    var visibleChannels: [ChannelItem] {
        Array(filteredChannels.prefix(visibleLimit))
    }

    var hasMoreChannels: Bool {
        filteredChannels.count > visibleLimit
    }

    var hasActiveFilters: Bool {
        !selectedRegion.isEmpty || !selectedGroup.isEmpty || !searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    func load() async {
        isLoading = true
        loadError = nil
        do {
            let result = try await catalogService.loadCatalog()
            brand = result.config.brand
            regions = result.config.regions
            groups = result.groups
            allChannels = result.allChannels
            featuredChannels = result.featuredChannels
            loadIssues = result.loadIssues
            isLoading = false

            if let pendingId = pendingDeepLinkChannelId {
                pendingDeepLinkChannelId = nil
                selectChannelById(pendingId)
            }
        } catch {
            loadError = "无法载入频道数据：\(error.localizedDescription)"
            isLoading = false
        }
    }

    func selectChannel(_ channel: ChannelItem) {
        playerController.play(channel: channel, sourceIndex: 0)
    }

    func selectChannelById(_ id: String) {
        if let match = allChannels.first(where: { $0.id == id || $0.sources.contains(where: { $0.id == id }) }) {
            selectChannel(match)
        }
    }

    func handleURL(_ url: URL) {
        guard let components = URLComponents(url: url, resolvingAgainstBaseURL: false),
              let items = components.queryItems else { return }

        if let region = items.first(where: { $0.name == "region" })?.value {
            selectedRegion = region
        }
        if let ch = items.first(where: { $0.name == "ch" })?.value, !ch.isEmpty {
            if allChannels.isEmpty {
                pendingDeepLinkChannelId = ch
            } else {
                selectChannelById(ch)
            }
        }
    }

    func loadMore() {
        visibleLimit += Self.pageSize
    }

    func resetFilters() {
        selectedRegion = ""
        selectedGroup = ""
        searchText = ""
    }

    func checkVisibleChannels() {
        checkTask?.cancel()
        let targets = visibleChannels
        guard !targets.isEmpty else { return }

        isCheckingVisible = true
        for ch in targets {
            availability[ch.id] = .queued
        }

        let total = targets.count
        checkProgressText = "正在检测 0 / \(total)…"

        checkTask = Task { [weak self] in
            guard let self else { return }
            var done = 0
            var index = 0

            await withTaskGroup(of: (String, AvailabilityStatus).self) { group in
                let maxConcurrent = 4
                while index < min(maxConcurrent, targets.count) {
                    let ch = targets[index]
                    index += 1
                    self.availability[ch.id] = .running
                    group.addTask {
                        let status = await self.catalogService.checkAvailability(for: ch)
                        return (ch.id, status)
                    }
                }

                for await (id, status) in group {
                    if Task.isCancelled { break }
                    self.availability[id] = status
                    done += 1
                    self.checkProgressText = "已检测 \(done) / \(total)"

                    if index < targets.count {
                        let next = targets[index]
                        index += 1
                        self.availability[next.id] = .running
                        group.addTask {
                            let nextStatus = await self.catalogService.checkAvailability(for: next)
                            return (next.id, nextStatus)
                        }
                    }
                }
            }

            if !Task.isCancelled {
                let okCount = targets.filter { self.availability[$0.id] == .ok }.count
                self.checkProgressText = "检测完成：\(okCount) / \(total) 路可访问"
                self.isCheckingVisible = false
            }
        }
    }

    func cancelCheck() {
        checkTask?.cancel()
        isCheckingVisible = false
        checkProgressText = "检测已停止"
    }

    private func resetLimit() {
        visibleLimit = Self.pageSize
    }

    private func startClock() {
        let localFmt = DateFormatter()
        localFmt.dateFormat = "HH:mm:ss"

        let utcFmt = DateFormatter()
        utcFmt.dateFormat = "HH:mm:ss"
        utcFmt.timeZone = TimeZone(secondsFromGMT: 0)

        clockTask = Task { [weak self] in
            while !Task.isCancelled {
                let now = Date()
                self?.localTimeText = localFmt.string(from: now)
                self?.utcTimeText = utcFmt.string(from: now)
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
    }
}
