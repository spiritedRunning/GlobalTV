import SwiftUI

struct ContentView: View {
    @StateObject private var vm = SignalDeskViewModel()

    var body: some View {
        NavigationStack {
            ZStack {
                SignalDeskTheme.bg.ignoresSafeArea()

                if vm.isLoading {
                    loadingView
                } else if let err = vm.loadError {
                    errorView(err)
                } else {
                    mainScrollView
                }
            }
            .preferredColorScheme(.dark)
            .task {
                if vm.allChannels.isEmpty {
                    await vm.load()
                }
            }
            .onOpenURL { url in
                vm.handleURL(url)
            }
        }
    }

    private var loadingView: some View {
        VStack(spacing: 14) {
            ProgressView()
                .tint(SignalDeskTheme.onAir)
            Text("正在载入世界信号台频道目录…")
                .font(.subheadline)
                .foregroundStyle(SignalDeskTheme.muted)
        }
    }

    private func errorView(_ message: String) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle")
                .font(.largeTitle)
                .foregroundStyle(SignalDeskTheme.onAir)
            Text("无法载入频道数据")
                .font(.headline)
                .foregroundStyle(SignalDeskTheme.ink)
            Text(message)
                .font(.caption)
                .foregroundStyle(SignalDeskTheme.muted)
                .multilineTextAlignment(.center)
                .padding(.horizontal)
            Button("重新加载") {
                Task { await vm.load() }
            }
            .buttonStyle(.borderedProminent)
            .tint(SignalDeskTheme.onAir)
        }
    }

    private var mainScrollView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                mastheadHeader
                PlayerMonitorView(controller: vm.playerController)
                if !vm.featuredChannels.isEmpty {
                    featuredSection
                }
                guideSection
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
    }

    private var mastheadHeader: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 4)
                        .fill(SignalDeskTheme.onAir)
                        .frame(width: 10, height: 26)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(vm.brand.name)
                            .font(.system(size: 15, weight: .heavy, design: .monospaced))
                            .foregroundStyle(SignalDeskTheme.ink)
                        Text(vm.brand.label)
                            .font(.caption2)
                            .foregroundStyle(SignalDeskTheme.muted)
                    }
                }
                Spacer()
                HStack(spacing: 12) {
                    clockItem(label: "LOCAL", value: vm.localTimeText)
                    clockItem(label: "UTC", value: vm.utcTimeText)
                }
            }

            Text(vm.brand.tagline)
                .font(.title2.weight(.bold))
                .foregroundStyle(SignalDeskTheme.ink)
            Text("来自 \(vm.regions.count) 个地区的 \(vm.allChannels.count) 个频道，原生直连播放。")
                .font(.caption)
                .foregroundStyle(SignalDeskTheme.muted)
        }
    }

    private func clockItem(label: String, value: String) -> some View {
        VStack(alignment: .trailing, spacing: 1) {
            Text(label)
                .font(.system(size: 9, weight: .semibold, design: .monospaced))
                .foregroundStyle(SignalDeskTheme.muted2)
            Text(value)
                .font(.system(size: 12, weight: .medium, design: .monospaced))
                .foregroundStyle(SignalDeskTheme.ink)
        }
    }

    private var featuredSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("FEATURED FEEDS")
                        .font(.system(size: 10, weight: .semibold, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.onAir)
                    Text("精选频道")
                        .font(.headline)
                        .foregroundStyle(SignalDeskTheme.ink)
                }
                Spacer()
                Text("\(vm.featuredChannels.count) FEEDS")
                    .font(.system(size: 11, weight: .medium, design: .monospaced))
                    .foregroundStyle(SignalDeskTheme.muted)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(vm.featuredChannels) { ch in
                        ChannelCardView(
                            channel: ch,
                            isSelected: vm.playerController.currentChannel?.id == ch.id,
                            availability: vm.availability[ch.id]
                        ) {
                            vm.selectChannel(ch)
                        }
                        .frame(width: 220)
                    }
                }
            }
        }
    }

    private var guideSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("CHANNEL GUIDE")
                        .font(.system(size: 10, weight: .semibold, design: .monospaced))
                        .foregroundStyle(SignalDeskTheme.onAir)
                    Text("频道目录")
                        .font(.headline)
                        .foregroundStyle(SignalDeskTheme.ink)
                }
                Spacer()
                Text("\(vm.filteredChannels.count) / \(vm.allChannels.count)")
                    .font(.system(size: 11, weight: .medium, design: .monospaced))
                    .foregroundStyle(SignalDeskTheme.muted)
            }

            // Search + Group Picker
            HStack(spacing: 10) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(SignalDeskTheme.muted)
                    TextField("搜索频道、地区或类型…", text: $vm.searchText)
                        .textFieldStyle(.plain)
                        .font(.subheadline)
                        .foregroundStyle(SignalDeskTheme.ink)
                    if !vm.searchText.isEmpty {
                        Button {
                            vm.searchText = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(SignalDeskTheme.muted)
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(SignalDeskTheme.surface, in: RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(SignalDeskTheme.line, lineWidth: 1))

                Menu {
                    Button("全部类型") { vm.selectedGroup = "" }
                    ForEach(vm.groups, id: \.self) { group in
                        Button(CategoryLabels.choiceLabel(for: group)) {
                            vm.selectedGroup = group
                        }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(vm.selectedGroup.isEmpty ? "类型" : CategoryLabels.label(for: vm.selectedGroup))
                            .font(.caption.weight(.medium))
                        Image(systemName: "chevron.down")
                            .font(.caption2)
                    }
                    .foregroundStyle(SignalDeskTheme.ink)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(SignalDeskTheme.surface, in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(SignalDeskTheme.line, lineWidth: 1))
                }
            }

            // Region chips
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    regionChip(code: "", title: "全部地区")
                    ForEach(vm.regions) { region in
                        regionChip(code: region.code, title: region.label)
                    }
                }
            }

            // Tools bar
            HStack {
                if !vm.checkProgressText.isEmpty {
                    Text(vm.checkProgressText)
                        .font(.caption)
                        .foregroundStyle(SignalDeskTheme.muted)
                } else {
                    Text("显示 \(vm.visibleChannels.count) / \(vm.filteredChannels.count) 个频道")
                        .font(.caption)
                        .foregroundStyle(SignalDeskTheme.muted)
                }

                Spacer()

                if vm.isCheckingVisible {
                    Button("停止检测") { vm.cancelCheck() }
                        .font(.caption.weight(.medium))
                        .foregroundStyle(SignalDeskTheme.onAir)
                } else {
                    Button("检测可见频道") { vm.checkVisibleChannels() }
                        .font(.caption.weight(.medium))
                        .foregroundStyle(SignalDeskTheme.ok)
                }

                if vm.hasActiveFilters {
                    Button("清除筛选") { vm.resetFilters() }
                        .font(.caption.weight(.medium))
                        .foregroundStyle(SignalDeskTheme.muted)
                        .padding(.leading, 8)
                }
            }

            // Grid
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 260), spacing: 12)], spacing: 12) {
                ForEach(vm.visibleChannels) { ch in
                    ChannelCardView(
                        channel: ch,
                        isSelected: vm.playerController.currentChannel?.id == ch.id,
                        availability: vm.availability[ch.id]
                    ) {
                        vm.selectChannel(ch)
                    }
                }
            }

            if vm.hasMoreChannels {
                Button {
                    vm.loadMore()
                } label: {
                    Text("加载更多（还有 \(vm.filteredChannels.count - vm.visibleChannels.count) 个）")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(SignalDeskTheme.ink)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(SignalDeskTheme.surface2, in: RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(SignalDeskTheme.lineStrong, lineWidth: 1))
                }
            }
        }
    }

    private func regionChip(code: String, title: String) -> some View {
        let active = vm.selectedRegion == code
        return Button {
            vm.selectedRegion = code
        } label: {
            Text(title)
                .font(.caption.weight(active ? .semibold : .regular))
                .foregroundStyle(active ? SignalDeskTheme.plateInk : SignalDeskTheme.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    active ? SignalDeskTheme.plate : SignalDeskTheme.surface,
                    in: Capsule()
                )
                .overlay(
                    Capsule().stroke(active ? Color.clear : SignalDeskTheme.line, lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }
}
