package com.globaltv.signaldesk.data

import com.globaltv.signaldesk.model.CategoryLabels
import com.globaltv.signaldesk.model.StreamProtocol
import java.net.URI

data class ParsedM3UEntry(
    val id: String,
    val tvgId: String,
    val name: String,
    val title: String,
    val logoUrl: String?,
    val region: String,
    val quality: String,
    val flags: List<String>,
    val primaryGroup: String,
    val groups: List<String>,
    val url: String,
    val streamProtocol: StreamProtocol,
    val protocolLabel: String,
    val probeTs: Boolean,
    val requiresHeaders: Boolean
)

object M3UParser {
    private val unsupportedSchemes = setOf(
        "rtmp", "rtmps", "rtmpe", "rtmpt", "rtmpte", "rtmpts",
        "mms", "mmsh", "mmst", "udp", "rtp", "srt"
    )

    private val flagAliases = mapOf(
        "geo-blocked" to "geo",
        "geo blocked" to "geo",
        "geoblocked" to "geo",
        "not 24/7" to "not24",
        "not 24-7" to "not24",
        "not24/7" to "not24"
    )

    private val attrRegex = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s]+))""")
    private val bracketRegex = Regex("""\s*\[([^\]]+)]\s*$""")
    private val qualityRegex = Regex("""\s*\((\d{3,4}[pi]|4K|UHD|HD|SD)\)\s*$""", RegexOption.IGNORE_CASE)
    private val extRegex = Regex("""\.(m3u8|mpd|m2ts|ts|flv|mp4|m4v|webm|mov|ogv)(?=$|[?#&/=;])""", RegexOption.IGNORE_CASE)

    fun fnv1aBase36(input: String): String {
        var hash = 0x811c9dc5u
        for (ch in input) {
            hash = hash xor ch.code.toUInt()
            hash *= 0x01000193u
        }
        return hash.toString(36)
    }

    fun parse(text: String, region: String): List<ParsedM3UEntry> {
        val entries = mutableListOf<ParsedM3UEntry>()
        var pendingExtinf: Pair<Map<String, String>, String>? = null
        var pendingRequiresHeaders = false

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTM3U", ignoreCase = true)) continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingExtinf = parseExtinf(line)
                pendingRequiresHeaders = false
                continue
            }

            if (line.startsWith("#EXTVLCOPT:", ignoreCase = true) ||
                line.startsWith("#KODIPROP:", ignoreCase = true)
            ) {
                val upper = line.uppercase()
                if (upper.contains("HTTP-USER-AGENT") || upper.contains("HTTP-REFERRER") || upper.contains("STREAMHEADER")) {
                    pendingRequiresHeaders = true
                }
                continue
            }

            if (line.startsWith("#")) continue

            val extinf = pendingExtinf ?: continue
            pendingExtinf = null

            val scheme = runCatching { URI(line).scheme?.lowercase() }.getOrNull() ?: continue
            val (attrs, rawTitle) = extinf
            val (parsedName, quality, flags) = parseTitle(rawTitle)

            val rawGroup = attrs["group-title"].orEmpty()
            val groups = rawGroup.split(';')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("undefined", ignoreCase = true) }
                .ifEmpty { listOf(CategoryLabels.OTHER_GROUP) }

            val tvgId = attrs["tvg-id"].orEmpty()
            val logoUrl = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }

            val requiresHeaders = pendingRequiresHeaders ||
                !attrs["http-user-agent"].isNullOrBlank() ||
                !attrs["http-referrer"].isNullOrBlank()
            pendingRequiresHeaders = false

            val (proto, protoLabel, probeTs) = detectProtocol(line, scheme)
            val id = "$region-${fnv1aBase36("$region|$tvgId|$line")}"

            entries.add(
                ParsedM3UEntry(
                    id = id,
                    tvgId = tvgId,
                    name = parsedName.ifEmpty { tvgId.ifEmpty { "未命名频道" } },
                    title = rawTitle,
                    logoUrl = logoUrl,
                    region = region,
                    quality = quality,
                    flags = flags,
                    primaryGroup = groups.first(),
                    groups = groups,
                    url = line,
                    streamProtocol = proto,
                    protocolLabel = protoLabel,
                    probeTs = probeTs,
                    requiresHeaders = requiresHeaders
                )
            )
        }

        return entries
    }

    private fun parseExtinf(line: String): Pair<Map<String, String>, String> {
        val body = if (line.startsWith("#EXTINF:", ignoreCase = true)) line.substring(8) else line
        var quote: Char? = null
        var separator = -1

        for (i in body.indices) {
            val ch = body[i]
            if ((ch == '"' || ch == '\'') && (quote == null || quote == ch)) {
                quote = if (quote == null) ch else null
            } else if (ch == ',' && quote == null) {
                separator = i
                break
            }
        }

        val attrPart = if (separator == -1) body else body.substring(0, separator)
        val title = if (separator == -1) "" else body.substring(separator + 1).trim()

        val attrs = mutableMapOf<String, String>()
        for (match in attrRegex.findAll(attrPart)) {
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }.trim()
            attrs[key] = value
        }
        return attrs to title
    }

    private fun parseTitle(rawTitle: String): Triple<String, String, List<String>> {
        var name = rawTitle.replace(Regex("\\s+"), " ").trim()
        var quality = ""
        val flags = mutableListOf<String>()
        var changed = true

        while (changed && name.isNotEmpty()) {
            changed = false
            val bracketMatch = bracketRegex.find(name)
            if (bracketMatch != null) {
                val tokens = bracketMatch.groupValues[1]
                    .split(';')
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                val mapped = tokens.mapNotNull { flagAliases[it] }
                if (tokens.isNotEmpty() && mapped.size == tokens.size) {
                    mapped.forEach { if (it !in flags) flags.add(it) }
                    name = name.substring(0, bracketMatch.range.first).trimEnd()
                    changed = true
                    continue
                }
            }

            if (quality.isEmpty()) {
                val qualityMatch = qualityRegex.find(name)
                if (qualityMatch != null) {
                    quality = qualityMatch.groupValues[1]
                    name = name.substring(0, qualityMatch.range.first).trimEnd()
                    changed = true
                }
            }
        }

        return Triple(name, quality, flags)
    }

    private fun detectProtocol(url: String, scheme: String): Triple<StreamProtocol, String, Boolean> {
        if (scheme == "rtsp" || scheme == "rtsps") {
            return Triple(StreamProtocol.RTSP, scheme.uppercase(), false)
        }
        if (scheme in unsupportedSchemes || (scheme != "http" && scheme != "https")) {
            return Triple(StreamProtocol.UNSUPPORTED, scheme.uppercase(), false)
        }

        val extMatch = extRegex.find(url.lowercase())
        if (extMatch != null) {
            return when (val ext = extMatch.groupValues[1].lowercase()) {
                "m3u8" -> Triple(StreamProtocol.HLS, "HLS", false)
                "mpd" -> Triple(StreamProtocol.DASH, "DASH", false)
                "ts", "m2ts" -> Triple(StreamProtocol.MPEGTS, "MPEG-TS", false)
                "flv" -> Triple(StreamProtocol.FLV, "FLV", false)
                else -> Triple(StreamProtocol.NATIVE, ext.uppercase(), false)
            }
        }

        return Triple(StreamProtocol.HLS, "HLS/TS", true)
    }
}
