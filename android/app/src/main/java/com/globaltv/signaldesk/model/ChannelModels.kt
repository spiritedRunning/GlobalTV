package com.globaltv.signaldesk.model

data class BrandConfig(
    val name: String = "SIGNAL DESK",
    val label: String = "世界信号台",
    val tagline: String = "把世界，调到眼前。"
)

data class RegionConfig(
    val code: String,
    val label: String,
    val en: String,
    val file: String
)

data class SiteConfig(
    val brand: BrandConfig,
    val regions: List<RegionConfig>,
    val featured: List<String>
)

enum class StreamProtocol(val displayLabel: String) {
    HLS("HLS"),
    DASH("DASH"),
    MPEGTS("MPEG-TS"),
    FLV("FLV"),
    NATIVE("MP4"),
    RTSP("RTSP"),
    UNSUPPORTED("UNSUPPORTED")
}

data class StreamSource(
    val id: String,
    val url: String,
    val tvgId: String,
    val region: String,
    val regionLabel: String,
    val name: String,
    val quality: String,
    val flags: List<String>,
    val streamProtocol: StreamProtocol,
    val protocolLabel: String,
    val probeTs: Boolean,
    val requiresHeaders: Boolean,
    val primaryGroup: String,
    val groups: List<String>,
    val title: String
) {
    val isPlayableOnAndroid: Boolean
        get() = streamProtocol != StreamProtocol.UNSUPPORTED
}

data class ChannelItem(
    val id: String,
    val tvgId: String,
    val baseId: String,
    val name: String,
    val logoUrl: String?,
    val region: String,
    val regionLabel: String,
    val regionEn: String,
    val regionOrder: Int,
    val primaryGroup: String,
    val groups: List<String>,
    val quality: String,
    val flags: List<String>,
    val sources: List<StreamSource>,
    val featuredRank: Int?,
    val searchText: String
) {
    val primarySource: StreamSource get() = sources.first()
    val displayProtocol: String
        get() = if (primarySource.probeTs) "HLS/TS" else primarySource.protocolLabel
    val hasNonDefaultProtocol: Boolean
        get() = primarySource.streamProtocol != StreamProtocol.HLS || primarySource.probeTs
}

sealed interface PlayerState {
    data object Idle : PlayerState
    data class Connecting(val sourceIndex: Int, val totalSources: Int) : PlayerState
    data class Playing(val sourceIndex: Int, val totalSources: Int) : PlayerState
    data class Buffering(val sourceIndex: Int, val totalSources: Int) : PlayerState
    data class Error(val message: String) : PlayerState

    val badgeText: String
        get() = when (this) {
            is Idle -> "STANDBY · 待选"
            is Connecting -> "TUNING · 正在连接"
            is Playing -> "ON AIR · 已连接"
            is Buffering -> "BUFFERING · 缓冲中"
            is Error -> "OFF AIR · 无法播放"
        }
}

enum class AvailabilityStatus(val shortLabel: String) {
    UNKNOWN("未确认"),
    QUEUED("排队"),
    RUNNING("检测中"),
    OK("可访问"),
    BROKEN("已失效"),
    INVALID("无法播放"),
    ERROR("出错")
}

object CategoryLabels {
    const val OTHER_GROUP = "其他"

    private val map = mapOf(
        "News" to "新闻",
        "General" to "综合",
        "Sports" to "体育",
        "Business" to "商业",
        "Documentary" to "纪实",
        "Movies" to "电影",
        "Series" to "剧集",
        "Classic" to "经典",
        "Comedy" to "喜剧",
        "Entertainment" to "娱乐",
        "Family" to "家庭",
        "Animation" to "动画",
        "Kids" to "少儿",
        "Science" to "科学",
        "Education" to "教育",
        "Music" to "音乐",
        "Travel" to "旅游",
        "Lifestyle" to "生活",
        "Cooking" to "美食",
        "Outdoor" to "户外",
        "Auto" to "汽车",
        "Culture" to "文化",
        "Religious" to "宗教",
        "Weather" to "天气",
        "Shop" to "购物",
        "Relax" to "休闲",
        "History" to "历史",
        "Nature" to "自然",
        "Fashion" to "时尚",
        "Food" to "美食",
        "BusinessNews" to "财经新闻"
    )

    fun label(raw: String): String {
        if (raw.isEmpty() || raw.equals("undefined", ignoreCase = true)) return OTHER_GROUP
        return map[raw] ?: raw
    }

    fun choiceLabel(raw: String): String {
        val zh = label(raw)
        if (raw.isEmpty() || raw.equals("undefined", ignoreCase = true) || !map.containsKey(raw) || raw == OTHER_GROUP) {
            return zh
        }
        return "$zh $raw"
    }

    fun flagLabel(flag: String): String = when (flag) {
        "geo" -> "地区限制"
        "not24" -> "非全天"
        else -> flag
    }
}
