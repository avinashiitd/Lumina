package app.lumina.tv.ui

import app.lumina.tv.data.SubtitleSource

private val releaseMonths = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/** "1994-10-14T00:00:00.000Z" becomes "14 Oct 1994". A bare year stays a year. */
fun releaseLabel(raw: String?): String? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    val match = Regex("""(\d{4})(?:-(\d{2}))?(?:-(\d{2}))?""").find(text) ?: return null
    val year = match.groupValues[1]
    val month = match.groupValues[2].toIntOrNull()
    val day = match.groupValues[3].toIntOrNull()
    if (month == null || month !in 1..12 || day == null || day !in 1..31) return year
    return "$day ${releaseMonths[month - 1]} $year"
}

fun Long.asClock(): String {
    if (this <= 0L) return "0:00"
    val total = this / 1000
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

fun subtitleMime(url: String): String {
    val clean = url.substringBefore("?").lowercase()
    return when {
        clean.endsWith(".vtt") -> androidx.media3.common.MimeTypes.TEXT_VTT
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> androidx.media3.common.MimeTypes.TEXT_SSA
        clean.endsWith(".ttml") || clean.endsWith(".xml") -> androidx.media3.common.MimeTypes.APPLICATION_TTML
        else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
    }
}

fun SubtitleSource.matches(preference: String): Boolean {
    if (preference.isBlank()) return false
    val lang = this.lang.lowercase()
    val pref = preference.lowercase()
    if (lang == pref || lang.startsWith("$pref-") || lang.startsWith("$pref.")) return true
    val aliases = mapOf(
        "en" to listOf("eng", "english"),
        "es" to listOf("spa", "es", "spanish"),
        "fr" to listOf("fre", "fra", "french"),
        "de" to listOf("ger", "deu", "german"),
        "hi" to listOf("hin", "hindi"),
        "pt" to listOf("por", "portuguese"),
        "ja" to listOf("jpn", "japanese"),
        "ko" to listOf("kor", "korean"),
    )
    return aliases[pref].orEmpty().any { lang == it || lang.startsWith(it) }
}
