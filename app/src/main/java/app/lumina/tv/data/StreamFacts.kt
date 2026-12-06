package app.lumina.tv.data

import java.util.Locale
import kotlin.math.roundToInt

/** Quality, size, and the other tags add-ons bury in a stream name or filename. */
internal fun streamPropertyLabels(
    name: String?,
    title: String?,
    description: String?,
    filename: String?,
    videoSizeBytes: Long?,
    addonName: String? = null,
): List<String> {
    val labels = mutableListOf<String>()
    qualityLabel(name, filename, title, description)?.let { labels += it }
    sizeLabel(listOf(title, description, name, filename), videoSizeBytes)?.let { labels += it }
    val notes = listOfNotNull(name, filename, title, description).joinToString("\n")
    labels += noteLabels(notes)
    providerLabel(listOfNotNull(title, description).joinToString("\n"), addonName)?.let { labels += it }
    return labels.take(8)
}

/** Numeric resolution rank for smart stream sorting (2160 = 4K, 1440, 1080, 720, etc.). */
internal fun streamResolutionRank(source: StreamSource): Int {
    for (field in listOf(source.name, source.filename, source.title, source.description)) {
        val found = resolutionsIn(field.orEmpty())
        if (found.isNotEmpty()) return found.maxOf { it.first }
    }
    return 0
}

/** Estimated file size in bytes for secondary sorting within the same resolution tier. */
internal fun streamEstimatedBytes(source: StreamSource): Long {
    source.videoSizeBytes?.takeIf { it in 1L..5_000_000_000_000L }?.let { return it }
    val text = listOfNotNull(source.title, source.description, source.name, source.filename).joinToString("\n")
    val match = SIZE.find(text) ?: return 0L
    val num = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
    val mult = when (match.groupValues[2].lowercase(Locale.US)) {
        "tib", "tb" -> 1_000_000_000_000.0
        "gib", "gb" -> 1_000_000_000.0
        "mib", "mb" -> 1_000_000.0
        else -> 1_000.0
    }
    return (num * mult).toLong()
}

/**
 * Smooth-playback score tuned for fast fiber (400 Mbps) + Android TV hardware decoders + ExoPlayer:
 * prefers cached 4K (3-35 GB) -> 4K REMUX -> 1080p -> 720p, favoring HDR10/HDR10+ & DD+/AAC
 * while demoting DV-only (no HDR fallback), TrueHD/DTS-HD, uncached links, and CAM/TS.
 */
internal fun streamSmoothnessScore(source: StreamSource): Int {
    if (source.directUrl == null) return -10_000
    val text = listOfNotNull(source.name, source.filename, source.title, source.description).joinToString("\n")
    var score = 0

    // 1. Cached / instant debrid status
    if (RX_CACHED.containsMatchIn(text)) score += 30
    if (RX_UNCACHED.containsMatchIn(text)) score -= 35

    // 2. Resolution + streaming bitrate sweet spot (4K preferred on 400 Mbps)
    val res = streamResolutionRank(source)
    val gb = streamEstimatedBytes(source) / 1_000_000_000.0
    val isRemux = RX_REMUX.containsMatchIn(text)
    score += when {
        CAM.containsMatchIn(text) -> -60
        res >= 2160 -> when {
            isRemux || gb > 35.0 -> 48
            gb in 3.0..35.0 || gb == 0.0 -> 60
            else -> 44
        }
        res >= 1440 -> 42
        res >= 1080 -> if (gb in 1.2..18.0 || gb == 0.0) 36 else 30
        res >= 720 -> 20
        res >= 480 -> 10
        else -> 4
    }

    // 3. HDR compatibility (HDR10/HDR10+/HLG native; DV-only without HDR fallback demoted)
    val hasDv = RX_DV.containsMatchIn(text)
    val hasHdr = RX_HDR10_PLUS.containsMatchIn(text) || RX_HDR10.containsMatchIn(text) || RX_HDR.containsMatchIn(text)
    if (hasHdr) score += 8
    else if (hasDv) score -= 14

    // 4. ExoPlayer audio reliability (DD+/AAC/AC3 native; TrueHD/DTS-HD higher risk)
    when {
        RX_DDP.containsMatchIn(text) || RX_AAC.containsMatchIn(text) || RX_AC3.containsMatchIn(text) -> score += 8
        RX_TRUEHD.containsMatchIn(text) || RX_DTSHD.containsMatchIn(text) -> score -= 8
    }

    // 5. Hardware codec & clean release source
    if (RX_HEVC.containsMatchIn(text) || RX_H264.containsMatchIn(text) || RX_AV1.containsMatchIn(text)) score += 5
    if (RX_WEBDL.containsMatchIn(text) || RX_BLURAY.containsMatchIn(text)) score += 4
    if (source.notWebReady) score -= 8

    return score
}

/**
 * Hardware-, connection-speed-, and subtitle-aware score used by Autoplay to pick the single best stream
 * for the active TV panel (4K/1080p, HDR10/DV), hardware decoders (HEVC/AV1), live throughput,
 * and preferred non-forced subtitle language.
 */
internal fun streamDeviceScore(
    source: StreamSource,
    profile: DevicePlaybackProfile,
    preferredSubtitleLang: String = "",
    cleanSdh: Boolean = false,
): Int {
    if (source.directUrl == null) return -10_000
    val text = listOfNotNull(source.name, source.filename, source.title, source.description).joinToString("\n")
    var score = 0

    // 1. Cached / instant debrid status
    if (RX_CACHED.containsMatchIn(text)) score += 30
    if (RX_UNCACHED.containsMatchIn(text)) score -= 40

    // 2. Resolution + file-size curve adapted to TV panel & live connection speed
    val res = streamResolutionRank(source)
    val gb = streamEstimatedBytes(source) / 1_000_000_000.0
    val isRemux = RX_REMUX.containsMatchIn(text)
    val speed = profile.downstreamMbps
    score += when {
        CAM.containsMatchIn(text) -> -60
        res >= 2160 && profile.supports4K && speed >= 80 -> when {
            isRemux || gb > 35.0 -> if (speed >= 150) 48 else 26
            gb in 3.0..35.0 || gb == 0.0 -> 62
            else -> 46
        }
        res >= 2160 && profile.supports4K && speed >= 35 -> when {
            isRemux || gb > 22.0 -> 18
            gb in 2.5..22.0 || gb == 0.0 -> 50
            else -> 36
        }
        res >= 2160 -> 16 // Slow connection or 1080p panel: prefer 1080p/720p instead
        res >= 1440 && speed >= 25 -> 42
        res >= 1080 -> when {
            speed < 15 && gb > 4.0 -> 18
            gb in 1.2..18.0 || gb == 0.0 -> if (profile.supports4K && speed >= 35) 38 else 56
            else -> 30
        }
        res >= 720 -> if (speed < 15) 48 else 22
        res >= 480 -> 12
        else -> 4
    }

    // 3. HDR & Dolby Vision panel match
    val hasDv = RX_DV.containsMatchIn(text)
    val hasHdr = RX_HDR10_PLUS.containsMatchIn(text) || RX_HDR10.containsMatchIn(text) || RX_HDR.containsMatchIn(text)
    if (hasHdr && profile.supportsHdr) score += 8
    if (hasDv && !hasHdr && !profile.supportsDolbyVision) score -= 18
    else if (hasDv && profile.supportsDolbyVision) score += 6

    // 4. Hardware decoder match (avoid software AV1/HEVC decode on older STBs)
    if (RX_AV1.containsMatchIn(text)) score += if (profile.supportsAv1) 6 else -18
    if (RX_HEVC.containsMatchIn(text)) score += if (profile.supportsHevc) 6 else -14
    if (RX_H264.containsMatchIn(text)) score += 4

    // 5. ExoPlayer audio reliability
    when {
        RX_DDP.containsMatchIn(text) || RX_AAC.containsMatchIn(text) || RX_AC3.containsMatchIn(text) -> score += 8
        RX_TRUEHD.containsMatchIn(text) || RX_DTSHD.containsMatchIn(text) -> score -= 8
    }

    if (RX_WEBDL.containsMatchIn(text) || RX_BLURAY.containsMatchIn(text)) score += 4
    if (source.notWebReady) score -= 10

    // 6. Preferred default subtitle language (prioritize non-forced tracks, demote forced-only)
    score += subtitleMatchBonus(source, text, preferredSubtitleLang, cleanSdh)
    return score
}

private fun subtitleMatchBonus(
    source: StreamSource,
    text: String,
    preferredLang: String,
    cleanSdh: Boolean,
): Int {
    val pref = preferredLang.trim().lowercase(Locale.US)
    if (pref.isEmpty()) return 0

    // 1. Inline subtitle tracks explicitly attached to the stream
    val matchingInline = source.subtitles.filter { subtitleMatchesLang(it, pref) }
    if (matchingInline.isNotEmpty()) {
        val nonForced = matchingInline.filterNot { isForcedSubtitleSource(it) }
        if (nonForced.isNotEmpty()) {
            if (!cleanSdh) return 24
            val hasClean = nonForced.any { !isSdhSubtitleSource(it) }
            return if (hasClean) 26 else 20
        }
        // Stream only advertises forced subtitles for the requested language.
        return -15
    }
    if (source.subtitles.isNotEmpty()) {
        // Inline subtitles exist for other language(s) (e.g., Polish) and none match preferredLang.
        return -25
    }

    // 2. Release/add-on metadata cues when subtitles are muxed inside the container
    if (RX_FORCED_SUB_ONLY.containsMatchIn(text) || RX_NO_SUBS.containsMatchIn(text)) return -18

    val hasPreferredSub = hasExplicitLangSubCue(text, pref)
    val hasPreferredLang = hasPreferredLangCue(text, pref)
    val hasOtherLang = hasOtherLanguageCue(text, pref)

    return when {
        hasPreferredSub -> 16
        hasPreferredLang && RX_MULTI_SUB.containsMatchIn(text) -> 16
        hasPreferredLang -> 10
        hasOtherLang -> when {
            RX_MULTI_SUB.containsMatchIn(text) -> 4
            RX_MULTI.containsMatchIn(text) -> -28 // e.g. MULTI.PL / 🇵🇱 Multi without preferred language
            else -> -40 // Purely foreign-tagged stream (e.g. Polish/French/German) without preferred language
        }
        RX_MULTI_SUB.containsMatchIn(text) -> 14
        RX_MULTI.containsMatchIn(text) -> 4
        else -> 0
    }
}

private fun subtitleMatchesLang(sub: SubtitleSource, pref: String): Boolean {
    val lang = sub.lang.trim().lowercase(Locale.US)
    val label = sub.label.trim().lowercase(Locale.US)
    val aliases = SUB_LANG_ALIASES[pref].orEmpty()
    if (lang == pref || lang.startsWith("$pref-") || lang.startsWith("${pref}_") || lang.startsWith("$pref.")) return true
    if (aliases.any { lang == it || lang.startsWith("$it-") || lang.startsWith("${it}_") || lang.startsWith("$it ") }) return true
    return aliases.any { it.length >= 4 && label.contains(it) }
}

private fun isForcedSubtitleSource(sub: SubtitleSource): Boolean =
    RX_FORCED_WORD.containsMatchIn(sub.label) ||
        RX_FORCED_WORD.containsMatchIn(sub.lang) ||
        RX_FORCED_WORD.containsMatchIn(sub.url)

private fun isSdhSubtitleSource(sub: SubtitleSource): Boolean {
    val label = sub.label.lowercase(Locale.US)
    return label.contains("sdh") || label.contains("cc") || label.contains("hearing")
}

private fun hasExplicitLangSubCue(text: String, pref: String): Boolean = when (pref) {
    "en" -> RX_EN_SUB.containsMatchIn(text)
    "hi" -> RX_HI_SUB.containsMatchIn(text)
    "es" -> RX_ES_SUB.containsMatchIn(text)
    "fr" -> RX_FR_SUB.containsMatchIn(text)
    "de" -> RX_DE_SUB.containsMatchIn(text)
    "pt" -> RX_PT_SUB.containsMatchIn(text)
    "ja" -> RX_JA_SUB.containsMatchIn(text)
    "ko" -> RX_KO_SUB.containsMatchIn(text)
    else -> false
}

private fun hasPreferredLangCue(text: String, pref: String): Boolean {
    if (SUB_LANG_FLAGS[pref].orEmpty().any { text.contains(it) }) return true
    return LANG_TAGS[pref]?.containsMatchIn(text) == true
}

private fun hasOtherLanguageCue(text: String, pref: String): Boolean {
    if (ALL_LANG_FLAGS.any { (code, flags) -> code != pref && flags.any { text.contains(it) } }) return true
    return LANG_TAGS.any { (code, rx) -> code != pref && rx.containsMatchIn(text) }
}

/** Left side of a source row. Drops a name that only repeats the add-on or the quality. */
internal fun streamHeading(addonName: String, name: String?): String {
    val first = name?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() } ?: return addonName
    var rest = first
    if (rest.startsWith(addonName, ignoreCase = true)) {
        rest = rest.substring(addonName.length).trim { it.isWhitespace() || it in "|-·:/" }
    }
    if (rest.isEmpty() || rest.equals(addonName, ignoreCase = true) || isPropertyLine(rest)) return addonName
    return "$addonName   ·   $rest"
}

/** Release name under the row. Skips the stats line that holds the size and seeders. */
internal fun streamReleaseName(title: String?, description: String?, filename: String?): String? {
    filename?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    return listOfNotNull(title, description)
        .flatMap { it.lines() }
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !isStatsLine(it) }
}

private fun qualityLabel(name: String?, filename: String?, title: String?, description: String?): String? {
    for (field in listOf(name, filename, title, description)) {
        val found = resolutionsIn(field.orEmpty())
        if (found.isNotEmpty()) return found.maxBy { it.first }.second
        camLabel(field.orEmpty())?.let { return it }
    }
    return null
}

private fun resolutionsIn(text: String): List<Pair<Int, String>> {
    if (text.isEmpty()) return emptyList()
    return RESOLUTION.findAll(text).map { match ->
        when (match.groupValues[1].lowercase(Locale.US)) {
            "2160p", "4k", "uhd" -> 2160 to "4K"
            "1440p" -> 1440 to "1440p"
            "1080p" -> 1080 to "1080p"
            "720p" -> 720 to "720p"
            "576p" -> 576 to "576p"
            "480p" -> 480 to "480p"
            else -> 360 to "360p"
        }
    }.toList()
}

private fun camLabel(text: String): String? {
    val match = CAM.find(text) ?: return null
    return when (match.groupValues[1].lowercase(Locale.US)) {
        "hdcam" -> "HDCAM"
        "hdts", "telesync", "ts" -> "TS"
        "scr" -> "SCR"
        "r5" -> "R5"
        else -> "CAM"
    }
}

private fun sizeLabel(fields: List<String?>, bytes: Long?): String? {
    val lines = fields.filterNotNull().flatMap { it.lines() }
    lines.firstOrNull { it.contains("💾") || it.contains("size", ignoreCase = true) }
        ?.let { sizeIn(it) }
        ?.let { return it }
    fields.forEach { field -> sizeIn(field.orEmpty())?.let { return it } }
    val stored = bytes?.takeIf { it in 1L..5_000_000_000_000L } ?: return null
    return formatBytes(stored)
}

private fun sizeIn(text: String): String? {
    val match = SIZE.find(text) ?: return null
    val number = prettyNumber(match.groupValues[1])
    val unit = when (match.groupValues[2].lowercase(Locale.US)) {
        "tib", "tb" -> "TB"
        "gib", "gb" -> "GB"
        "mib", "mb" -> "MB"
        else -> "KB"
    }
    return "$number $unit"
}

private fun formatBytes(bytes: Long): String {
    val gb = bytes / 1_000_000_000.0
    if (gb >= 1.0) return String.format(Locale.US, "%.1f", gb).removeSuffix(".0") + " GB"
    val mb = bytes / 1_000_000.0
    if (mb >= 1.0) return "${mb.roundToInt()} MB"
    return "${(bytes / 1_000.0).roundToInt().coerceAtLeast(1)} KB"
}

private fun noteLabels(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val labels = mutableListOf<String>()
    if (RX_DV.containsMatchIn(text)) labels += "DV"
    when {
        RX_HDR10_PLUS.containsMatchIn(text) -> labels += "HDR10+"
        RX_HDR10.containsMatchIn(text) -> labels += "HDR10"
        RX_HDR.containsMatchIn(text) -> labels += "HDR"
    }
    when {
        RX_AV1.containsMatchIn(text) -> labels += "AV1"
        RX_HEVC.containsMatchIn(text) -> labels += "HEVC"
        RX_H264.containsMatchIn(text) -> labels += "H.264"
        RX_VP9.containsMatchIn(text) -> labels += "VP9"
    }
    when {
        RX_ATMOS.containsMatchIn(text) -> labels += "Atmos"
        RX_TRUEHD.containsMatchIn(text) -> labels += "TrueHD"
        RX_DTSHD.containsMatchIn(text) -> labels += "DTS-HD"
        RX_DTS.containsMatchIn(text) -> labels += "DTS"
        RX_DDP.containsMatchIn(text) -> labels += "DD+"
        RX_AAC.containsMatchIn(text) -> labels += "AAC"
    }
    when {
        RX_REMUX.containsMatchIn(text) -> labels += "REMUX"
        RX_BLURAY.containsMatchIn(text) -> labels += "BluRay"
        RX_WEBDL.containsMatchIn(text) -> labels += "WEB-DL"
        RX_WEBRIP.containsMatchIn(text) -> labels += "WEBRip"
        RX_WEB.containsMatchIn(text) -> labels += "WEB"
        RX_HDTV.containsMatchIn(text) -> labels += "HDTV"
        RX_DVDRIP.containsMatchIn(text) -> labels += "DVDRip"
    }
    when {
        RX_DUAL.containsMatchIn(text) -> labels += "Dual"
        RX_MULTI.containsMatchIn(text) -> labels += "Multi"
    }
    return labels
}

private fun prettyNumber(raw: String): String {
    val text = raw.replace(',', '.')
    if (!text.contains('.')) return text
    return text.trimEnd('0').trimEnd('.')
}

private fun providerLabel(text: String, addonName: String?): String? {
    val match = PROVIDER.find(text) ?: return null
    val name = match.groupValues[1].trim().trimEnd('.', '|', '-', '·')
    if (name.isEmpty() || name.length > 24) return null
    if (addonName != null && name.equals(addonName, ignoreCase = true)) return null
    return name
}

private fun isPropertyLine(line: String): Boolean {
    val stripped = PROPERTY_WORD.replace(line, " ")
    return line.any { it.isLetterOrDigit() } && stripped.none { it.isLetterOrDigit() }
}

private fun isStatsLine(line: String): Boolean {
    val trimmed = line.trimStart()
    return trimmed.startsWith("👤") || trimmed.startsWith("💾") || trimmed.startsWith("⚙") ||
        trimmed.startsWith("👥") || RX_SEEDERS.containsMatchIn(trimmed)
}

// Pre-compiled once at startup instead of compiling 24 Regex objects per stream row.
private val RESOLUTION = Regex("(?i)(?<![A-Za-z0-9])(2160p|1440p|1080p|720p|576p|480p|360p|4k|uhd)(?![A-Za-z0-9])")
private val CAM = Regex("(?i)(?<![A-Za-z0-9])(hdcam|hdts|telesync|cam|scr|r5)(?![A-Za-z0-9])")
private val SIZE = Regex("(?i)(?<![A-Za-z0-9])(\\d+(?:[.,]\\d+)?)\\s*(TiB|GiB|MiB|KiB|TB|GB|MB|KB)(?![A-Za-z])")
private val PROVIDER = Regex("⚙\\uFE0F?\\s*([^\\n]+)")
private val RX_SEEDERS = Regex("(?i)^seeders?\\b")
private val RX_DV = Regex("dolby\\s*vision|dovi|(?<![A-Za-z0-9])dv(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_HDR10_PLUS = Regex("(?<![A-Za-z0-9])hdr10\\+", RegexOption.IGNORE_CASE)
private val RX_HDR10 = Regex("(?<![A-Za-z0-9])hdr10(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_HDR = Regex("(?<![A-Za-z0-9])hdr(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_AV1 = Regex("(?<![A-Za-z0-9])av1(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_HEVC = Regex("(?<![A-Za-z0-9])(hevc|x265|h\\.?265)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_H264 = Regex("(?<![A-Za-z0-9])(x264|h\\.?264)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_VP9 = Regex("(?<![A-Za-z0-9])vp9(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_ATMOS = Regex("(?<![A-Za-z0-9])atmos(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_TRUEHD = Regex("(?<![A-Za-z0-9])truehd(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DTSHD = Regex("(?<![A-Za-z0-9])dts[-.]?hd(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DTS = Regex("(?<![A-Za-z0-9])dts(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DDP = Regex("(?<![A-Za-z0-9])(ddp|dd\\+|e-?ac-?3)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val RX_AC3 = Regex("(?<![A-Za-z0-9])(ac-?3|dd5\\.1)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val RX_AAC = Regex("(?<![A-Za-z0-9])aac(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_CACHED = Regex("(\\[(?:RD|AD|PM|TB|DL|OC|ED|PK)\\+\\]|⚡|\\bcached\\b)", RegexOption.IGNORE_CASE)
private val RX_UNCACHED = Regex("(\\[(?:RD|AD|PM|TB|DL)\\s+download\\]|⏳|\\buncached\\b)", RegexOption.IGNORE_CASE)
private val RX_REMUX = Regex("(?<![A-Za-z0-9])remux(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_BLURAY = Regex("(?<![A-Za-z0-9])(bluray|blu-ray|bdrip|brrip)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_WEBDL = Regex("(?<![A-Za-z0-9])web-?dl(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_WEBRIP = Regex("(?<![A-Za-z0-9])webrip(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_WEB = Regex("(?<![A-Za-z0-9])web(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_HDTV = Regex("(?<![A-Za-z0-9])hdtv(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DVDRIP = Regex("(?<![A-Za-z0-9])dvdrip(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DUAL = Regex("(?<![A-Za-z0-9])dual(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_MULTI = Regex("(?<![A-Za-z0-9])multi(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_FORCED_WORD = Regex("(?<![A-Za-z0-9])forced(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_FORCED_SUB_ONLY = Regex("(?<![A-Za-z0-9])(?:forced[-\\s.]*subs?|subs?[-\\s.]*forced)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_NO_SUBS = Regex("(?<![A-Za-z0-9])no[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_MULTI_SUB = Regex("(?<![A-Za-z0-9])multi[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_EN_SUB = Regex("(?<![A-Za-z0-9])(?:e-?subs?|eng(?:lish)?[-\\s.]*subs?)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_HI_SUB = Regex("(?<![A-Za-z0-9])hin(?:di)?[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_ES_SUB = Regex("(?<![A-Za-z0-9])(?:spa(?:nish)?|esp)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_FR_SUB = Regex("(?<![A-Za-z0-9])(?:fre|fra|french)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_DE_SUB = Regex("(?<![A-Za-z0-9])(?:ger|deu|german)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_PT_SUB = Regex("(?<![A-Za-z0-9])(?:por|pt|portuguese)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_JA_SUB = Regex("(?<![A-Za-z0-9])(?:jpn|jap|japanese)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val RX_KO_SUB = Regex("(?<![A-Za-z0-9])(?:kor|korean)[-\\s.]*subs?(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
private val SUB_LANG_ALIASES = mapOf(
    "en" to listOf("eng", "english"),
    "es" to listOf("spa", "es", "spanish"),
    "fr" to listOf("fre", "fra", "french"),
    "de" to listOf("ger", "deu", "german"),
    "hi" to listOf("hin", "hindi"),
    "pt" to listOf("por", "portuguese"),
    "ja" to listOf("jpn", "japanese"),
    "ko" to listOf("kor", "korean"),
)
private val SUB_LANG_FLAGS = mapOf(
    "en" to listOf("🇬🇧", "🇺🇸"),
    "hi" to listOf("🇮🇳"),
    "es" to listOf("🇪🇸", "🇲🇽"),
    "fr" to listOf("🇫🇷"),
    "de" to listOf("🇩🇪"),
    "pt" to listOf("🇧🇷", "🇵🇹"),
    "ja" to listOf("🇯🇵"),
    "ko" to listOf("🇰🇷"),
)
private val ALL_LANG_FLAGS = SUB_LANG_FLAGS + mapOf(
    "pl" to listOf("🇵🇱"),
    "it" to listOf("🇮🇹"),
    "ru" to listOf("🇷🇺"),
    "uk" to listOf("🇺🇦"),
    "cs" to listOf("🇨🇿"),
    "hu" to listOf("🇭🇺"),
    "nl" to listOf("🇳🇱"),
    "tr" to listOf("🇹🇷"),
    "el" to listOf("🇬🇷"),
    "sv" to listOf("🇸🇪"),
    "no" to listOf("🇳🇴"),
    "da" to listOf("🇩🇰"),
    "fi" to listOf("🇫🇮"),
    "ro" to listOf("🇷🇴"),
    "bg" to listOf("🇧🇬"),
    "hr" to listOf("🇭🇷"),
    "sk" to listOf("🇸🇰"),
    "ar" to listOf("🇦🇪", "🇸🇦"),
    "zh" to listOf("🇨🇳", "🇹🇼"),
    "vi" to listOf("🇻🇳"),
    "th" to listOf("🇹🇭"),
    "id" to listOf("🇮🇩"),
)
private val LANG_TAGS = mapOf(
    "en" to Regex("(?<![A-Za-z0-9])(?:eng|english)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "pl" to Regex("(?<![A-Za-z0-9])(?:polish|napisy|lektor|dub\\.?pl|pl\\.?dub|pl\\.?sub|sub\\.?pl|pl)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "fr" to Regex("(?<![A-Za-z0-9])(?:french|truefrench|vostfr|vff|vfq)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "de" to Regex("(?<![A-Za-z0-9])(?:german|deutsch|ger)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "es" to Regex("(?<![A-Za-z0-9])(?:spanish|latino|castellano|espanol|español)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "it" to Regex("(?<![A-Za-z0-9])(?:italian|italiano|ita)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "ru" to Regex("(?<![A-Za-z0-9])(?:russian|rus)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "uk" to Regex("(?<![A-Za-z0-9])(?:ukrainian|ukr)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "cs" to Regex("(?<![A-Za-z0-9])(?:czech|cz)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "hu" to Regex("(?<![A-Za-z0-9])(?:hungarian|hun)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "nl" to Regex("(?<![A-Za-z0-9])(?:dutch|nl)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "pt" to Regex("(?<![A-Za-z0-9])(?:portuguese|dublado|legendado|pt-?br)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "tr" to Regex("(?<![A-Za-z0-9])(?:turkish|tur)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "ar" to Regex("(?<![A-Za-z0-9])(?:arabic|ara)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "hi" to Regex("(?<![A-Za-z0-9])(?:hindi|hin)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "ja" to Regex("(?<![A-Za-z0-9])(?:japanese|jpn)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "ko" to Regex("(?<![A-Za-z0-9])(?:korean|kor)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
    "zh" to Regex("(?<![A-Za-z0-9])(?:chinese|mandarin|cantonese|chs|cht)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE),
)
private val PROPERTY_WORD = Regex(
    "(?i)(?<![A-Za-z0-9])(?:2160p|1440p|1080p|720p|576p|480p|360p|4k|uhd|hdcam|hdts|telesync|cam|scr|r5|" +
        "hdr10\\+|hdr10|hdr|dolby\\s*vision|dovi|dv|atmos|truehd|dts[-.]?hd|dts|ddp\\d*(?:\\.\\d+)?|dd\\+|" +
        "e-?ac-?3|aac|av1|hevc|x265|h\\.?265|x264|h\\.?264|vp9|remux|bluray|blu-ray|bdrip|brrip|" +
        "web-?dl|webrip|web|hdtv|dvdrip|dual|multi|\\d+(?:[.,]\\d+)?\\s*(?:tib|gib|mib|kib|tb|gb|mb|kb))(?![A-Za-z])",
)
