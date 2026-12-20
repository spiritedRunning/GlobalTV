package com.globaltv.signaldesk.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.globaltv.signaldesk.data.CatalogRepository
import com.globaltv.signaldesk.model.AvailabilityStatus
import com.globaltv.signaldesk.model.BrandConfig
import com.globaltv.signaldesk.model.ChannelItem
import com.globaltv.signaldesk.model.RegionConfig
import com.globaltv.signaldesk.player.LivePlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ClockState(
    val label: String = "UTC",
    val time: String = "--:--:--"
)

class SignalDeskViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        const val PAGE_SIZE = 48
    }

    private val repository = CatalogRepository(application)
    val playerController = LivePlayerController(application)

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _brand = MutableStateFlow(BrandConfig())
    val brand: StateFlow<BrandConfig> = _brand.asStateFlow()

    private val _regions = MutableStateFlow<List<RegionConfig>>(emptyList())
    val regions: StateFlow<List<RegionConfig>> = _regions.asStateFlow()

    private val _groups = MutableStateFlow<List<String>>(emptyList())
    val groups: StateFlow<List<String>> = _groups.asStateFlow()

    private val _allChannels = MutableStateFlow<List<ChannelItem>>(emptyList())
    val allChannels: StateFlow<List<ChannelItem>> = _allChannels.asStateFlow()

    private val _featuredChannels = MutableStateFlow<List<ChannelItem>>(emptyList())
    val featuredChannels: StateFlow<List<ChannelItem>> = _featuredChannels.asStateFlow()

    private val _selectedRegion = MutableStateFlow("")
    val selectedRegion: StateFlow<String> = _selectedRegion.asStateFlow()

    private val _selectedGroup = MutableStateFlow("")
    val selectedGroup: StateFlow<String> = _selectedGroup.asStateFlow()

    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()

    private val _visibleLimit = MutableStateFlow(PAGE_SIZE)
    val visibleLimit: StateFlow<Int> = _visibleLimit.asStateFlow()

    private val _availability = MutableStateFlow<Map<String, AvailabilityStatus>>(emptyMap())
    val availability: StateFlow<Map<String, AvailabilityStatus>> = _availability.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _checkProgress = MutableStateFlow("")
    val checkProgress: StateFlow<String> = _checkProgress.asStateFlow()

    private val _clock = MutableStateFlow(ClockState())
    val clock: StateFlow<ClockState> = _clock.asStateFlow()

    val filteredChannels: StateFlow<List<ChannelItem>> = combine(
        _allChannels,
        _selectedRegion,
        _selectedGroup,
        _searchText
    ) { all, region, group, query ->
        val q = query.trim().lowercase()
        all.filter { ch ->
            (region.isEmpty() || ch.region == region) &&
                (group.isEmpty() || group in ch.groups) &&
                (q.isEmpty() || ch.searchText.contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var checkJob: Job? = null
    private var pendingChannelId: String? = null

    init {
        startClock()
        loadCatalog()
    }

    fun loadCatalog() {
        viewModelScope.launch {
            _isLoading.value = true
            _loadError.value = null
            runCatching { repository.loadCatalog() }
                .onSuccess { result ->
                    _brand.value = result.config.brand
                    _regions.value = result.config.regions
                    _groups.value = result.groups
                    _allChannels.value = result.allChannels
                    _featuredChannels.value = result.featuredChannels
                    _isLoading.value = false

                    pendingChannelId?.let { id ->
                        pendingChannelId = null
                        selectChannelById(id)
                    }
                }
                .onFailure { err ->
                    _loadError.value = "无法载入频道数据：${err.localizedMessage ?: "网络错误"}"
                    _isLoading.value = false
                }
        }
    }

    fun selectChannel(channel: ChannelItem) {
        playerController.play(channel, 0)
        updateChannelClock()
    }

    fun selectChannelById(id: String) {
        val match = _allChannels.value.firstOrNull { ch ->
            ch.id == id || ch.sources.any { it.id == id }
        }
        if (match != null) {
            selectChannel(match)
        }
    }

    fun handleDeepLink(uri: Uri?) {
        if (uri == null) return
        uri.getQueryParameter("region")?.let { _selectedRegion.value = it }
        val ch = uri.getQueryParameter("ch")
        if (!ch.isNullOrBlank()) {
            if (_allChannels.value.isEmpty()) {
                pendingChannelId = ch
            } else {
                selectChannelById(ch)
            }
        }
    }

    fun setRegion(code: String) {
        _selectedRegion.value = code
        _visibleLimit.value = PAGE_SIZE
    }

    fun setGroup(group: String) {
        _selectedGroup.value = group
        _visibleLimit.value = PAGE_SIZE
    }

    fun setSearch(query: String) {
        _searchText.value = query
        _visibleLimit.value = PAGE_SIZE
    }

    fun resetFilters() {
        _selectedRegion.value = ""
        _selectedGroup.value = ""
        _searchText.value = ""
        _visibleLimit.value = PAGE_SIZE
    }

    fun loadMore() {
        _visibleLimit.value += PAGE_SIZE
    }

    fun checkVisibleChannels() {
        checkJob?.cancel()
        val targets = filteredChannels.value.take(_visibleLimit.value)
        if (targets.isEmpty()) return

        _isChecking.value = true
        val initialMap = _availability.value.toMutableMap()
        targets.forEach { initialMap[it.id] = AvailabilityStatus.QUEUED }
        _availability.value = initialMap
        _checkProgress.value = "正在检测 0 / ${targets.size}…"

        checkJob = viewModelScope.launch {
            val semaphore = Semaphore(4)
            var done = 0
            targets.map { ch ->
                async {
                    semaphore.withPermit {
                        updateStatus(ch.id, AvailabilityStatus.RUNNING)
                        val status = repository.checkAvailability(ch)
                        updateStatus(ch.id, status)
                        done += 1
                        _checkProgress.value = "已检测 $done / ${targets.size}"
                    }
                }
            }.awaitAll()

            val okCount = targets.count { _availability.value[it.id] == AvailabilityStatus.OK }
            _checkProgress.value = "检测完成：$okCount / ${targets.size} 路可访问"
            _isChecking.value = false
        }
    }

    fun cancelCheck() {
        checkJob?.cancel()
        _isChecking.value = false
        _checkProgress.value = "检测已停止"
    }

    private fun updateStatus(id: String, status: AvailabilityStatus) {
        val next = _availability.value.toMutableMap()
        next[id] = status
        _availability.value = next
    }

    private fun startClock() {
        viewModelScope.launch {
            while (true) {
                updateChannelClock()
                delay(1000)
            }
        }
    }

    private fun updateChannelClock() {
        val region = playerController.currentChannel.value?.region.orEmpty()
        val (label, tzId) = timezoneForRegion(region)
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone(tzId)
        }
        _clock.value = ClockState(
            label = label,
            time = fmt.format(Date())
        )
    }

    private fun timezoneForRegion(region: String): Pair<String, String> = when (region.lowercase()) {
        "us" -> "US · ET" to "America/New_York"
        "uk" -> "UK · GMT" to "Europe/London"
        "sg" -> "SG · SGT" to "Asia/Singapore"
        "au" -> "AU · SYD" to "Australia/Sydney"
        "jp" -> "JP · JST" to "Asia/Tokyo"
        "kr" -> "KR · KST" to "Asia/Seoul"
        "in" -> "IN · IST" to "Asia/Kolkata"
        "cn" -> "CN · CST" to "Asia/Shanghai"
        "hk" -> "HK · HKT" to "Asia/Hong_Kong"
        "tw" -> "TW · TST" to "Asia/Taipei"
        "mo" -> "MO · MOT" to "Asia/Macau"
        else -> "UTC" to "UTC"
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}
