package com.globaltv.signaldesk.data

import android.content.Context
import com.globaltv.signaldesk.model.AvailabilityStatus
import com.globaltv.signaldesk.model.BrandConfig
import com.globaltv.signaldesk.model.CategoryLabels
import com.globaltv.signaldesk.model.ChannelItem
import com.globaltv.signaldesk.model.RegionConfig
import com.globaltv.signaldesk.model.SiteConfig
import com.globaltv.signaldesk.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CatalogResult(
    val config: SiteConfig,
    val allChannels: List<ChannelItem>,
    val featuredChannels: List<ChannelItem>,
    val groups: List<String>,
    val loadIssues: List<String>
)

class CatalogRepository(private val context: Context) {
    companion object {
        const val BASE_URL = "https://stevenspage.github.io/globaltvstation/"
    }

    suspend fun loadCatalog(): CatalogResult = withContext(Dispatchers.IO) {
        val siteJsonText = fetchTextOrAsset("data/site.json")
        val config = parseSiteConfig(siteJsonText)

        val loadIssues = mutableListOf<String>()
        val regionalResults = config.regions.mapIndexed { index, region ->
            async {
                runCatching {
                    val m3uText = fetchTextOrAsset(region.file)
                    M3UParser.parse(m3uText, region.code).map { entry -> Triple(entry, region, index) }
                }.getOrElse {
                    synchronized(loadIssues) {
                        loadIssues.add("${region.label} (${region.code}) 播放列表加载失败")
                    }
                    emptyList()
                }
            }
        }.awaitAll().flatten()

        buildCatalog(regionalResults, config, loadIssues)
    }

    private fun fetchTextOrAsset(relativePath: String): String {
        return runCatching { fetchText("$BASE_URL$relativePath") }
            .getOrElse {
                context.assets.open(relativePath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
    }

    suspend fun checkAvailability(channel: ChannelItem): AvailabilityStatus = withContext(Dispatchers.IO) {
        val source = channel.primarySource
        if (!source.isPlayableOnAndroid || source.requiresHeaders) {
            return@withContext AvailabilityStatus.INVALID
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(source.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("Range", "bytes=0-1023")
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            if (code !in 200..399) return@withContext AvailabilityStatus.BROKEN

            val contentType = conn.contentType?.lowercase().orEmpty()
            if (contentType.contains("text/html")) return@withContext AvailabilityStatus.BROKEN

            val snippet = conn.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(512)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }
            if (snippet.contains("#EXTM3U") || snippet.contains("#EXT-X-")) {
                return@withContext AvailabilityStatus.OK
            }
            if (snippet.lowercase().contains("<html") || snippet.lowercase().contains("<!doctype html")) {
                return@withContext AvailabilityStatus.BROKEN
            }
            AvailabilityStatus.OK
        } catch (_: Exception) {
            AvailabilityStatus.BROKEN
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode} for $urlString")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseSiteConfig(jsonText: String): SiteConfig {
        val root = JSONObject(jsonText)
        val brandObj = root.optJSONObject("brand")
        val brand = BrandConfig(
            name = brandObj?.optString("name", "SIGNAL DESK") ?: "SIGNAL DESK",
            label = brandObj?.optString("label", "世界信号台") ?: "世界信号台",
            tagline = brandObj?.optString("tagline", "把世界，调到眼前。") ?: "把世界，调到眼前。"
        )

        val regionsArr = root.optJSONArray("regions")
        val regions = mutableListOf<RegionConfig>()
        if (regionsArr != null) {
            for (i in 0 until regionsArr.length()) {
                val item = regionsArr.getJSONObject(i)
                regions.add(
                    RegionConfig(
                        code = item.getString("code"),
                        label = item.getString("label"),
                        en = item.optString("en", ""),
                        file = item.getString("file")
                    )
                )
            }
        }

        val featuredArr = root.optJSONArray("featured")
        val featured = mutableListOf<String>()
        if (featuredArr != null) {
            for (i in 0 until featuredArr.length()) {
                val id = featuredArr.optString(i, "").trim()
                if (id.isNotEmpty() && id !in featured) featured.add(id)
            }
        }

        return SiteConfig(brand, regions, featured)
    }

    private fun buildCatalog(
        entries: List<Triple<ParsedM3UEntry, RegionConfig, Int>>,
        config: SiteConfig,
        loadIssues: List<String>
    ): CatalogResult {
        val featuredRankById = mutableMapOf<String, Int>()
        val matchedIds = mutableSetOf<String>()

        config.featured.forEachIndexed { rank, featuredId ->
            val target = featuredId.lowercase()
            val exact = entries.firstOrNull { (e, _, _) ->
                e.id !in matchedIds && e.tvgId.lowercase() == target
            }
            if (exact != null) {
                matchedIds.add(exact.first.id)
                featuredRankById[exact.first.id] = rank
                return@forEachIndexed
            }

            val targetBase = baseIdOf(featuredId)
            if (targetBase.isNotEmpty()) {
                val fallback = entries.firstOrNull { (e, _, _) ->
                    e.id !in matchedIds && baseIdOf(e.tvgId) == targetBase
                }
                if (fallback != null) {
                    matchedIds.add(fallback.first.id)
                    featuredRankById[fallback.first.id] = rank
                }
            }
        }

        val grouped = LinkedHashMap<String, MutableList<Triple<ParsedM3UEntry, RegionConfig, Int>>>()
        for (item in entries) {
            val bId = baseIdOf(item.first.tvgId)
            val key = if (bId.isEmpty()) "single:${item.first.id}" else "${item.second.code}:$bId"
            grouped.getOrPut(key) { mutableListOf() }.add(item)
        }

        val channels = mutableListOf<ChannelItem>()
        val groupSet = mutableSetOf<String>()

        for ((_, items) in grouped) {
            val sorted = items.sortedBy { featuredRankById[it.first.id] ?: Int.MAX_VALUE }
            val primary = sorted.first()

            val seenUrls = mutableSetOf<String>()
            val sources = mutableListOf<StreamSource>()
            for ((entry, region, _) in sorted) {
                if (!seenUrls.add(entry.url)) continue
                sources.add(
                    StreamSource(
                        id = entry.id,
                        url = entry.url,
                        tvgId = entry.tvgId,
                        region = region.code,
                        regionLabel = region.label,
                        name = entry.name,
                        quality = entry.quality,
                        flags = entry.flags,
                        streamProtocol = entry.streamProtocol,
                        protocolLabel = entry.protocolLabel,
                        probeTs = entry.probeTs,
                        requiresHeaders = entry.requiresHeaders,
                        primaryGroup = entry.primaryGroup,
                        groups = entry.groups,
                        title = entry.title
                    )
                )
            }

            val allGroups = sorted.flatMap { it.first.groups }.distinct()
            groupSet.addAll(allGroups)
            val allFlags = sorted.flatMap { it.first.flags }.distinct()
            val bestLogo = sorted.firstNotNullOfOrNull { it.first.logoUrl }
            val bestRank = sorted.mapNotNull { featuredRankById[it.first.id] }.minOrNull()

            val searchText = (listOf(
                primary.first.name,
                primary.first.tvgId,
                primary.second.code,
                primary.second.label,
                primary.second.en,
                primary.first.quality,
                primary.first.protocolLabel
            ) + allGroups + allGroups.map { CategoryLabels.label(it) } + allFlags.map { CategoryLabels.flagLabel(it) })
                .joinToString(" ")
                .lowercase()

            channels.add(
                ChannelItem(
                    id = primary.first.id,
                    tvgId = primary.first.tvgId,
                    baseId = baseIdOf(primary.first.tvgId),
                    name = primary.first.name,
                    logoUrl = bestLogo,
                    region = primary.second.code,
                    regionLabel = primary.second.label,
                    regionEn = primary.second.en,
                    regionOrder = primary.third,
                    primaryGroup = primary.first.primaryGroup,
                    groups = allGroups,
                    quality = primary.first.quality,
                    flags = allFlags,
                    sources = sources,
                    featuredRank = bestRank,
                    searchText = searchText
                )
            )
        }

        channels.sortWith(
            compareBy<ChannelItem>(
                { it.featuredRank ?: Int.MAX_VALUE },
                { it.regionOrder },
                { it.name.lowercase() }
            )
        )

        val featured = channels.filter { it.featuredRank != null }.sortedBy { it.featuredRank }
        val sortedGroups = groupSet.sortedBy { CategoryLabels.label(it) }

        return CatalogResult(
            config = config,
            allChannels = channels,
            featuredChannels = featured,
            groups = sortedGroups,
            loadIssues = loadIssues
        )
    }

    private fun baseIdOf(tvgId: String): String =
        tvgId.trim().substringBefore('@').lowercase()
}
