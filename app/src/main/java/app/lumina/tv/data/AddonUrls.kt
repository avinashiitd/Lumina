package app.lumina.tv.data

/**
 * Stremio transport URLs.
 *
 * Path ids are encoded (episode ids contain colons). Catalog extras keep the
 * `key=value&key2=value2` shape, with only the key and the value encoded.
 * Fully encoding that string breaks Cinemeta's catalog redirect.
 */
object AddonUrls {
    const val CINEMETA = "https://v3-cinemeta.strem.io/manifest.json"

    fun normalizeManifestUrl(input: String): String {
        var url = input.trim()
        if (url.startsWith("stremio://", ignoreCase = true)) {
            url = "https://" + url.substring("stremio://".length)
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        url = url.substringBefore("#")
        while (url.endsWith("/")) url = url.dropLast(1)
        if (url.endsWith("/configure")) {
            url = url.removeSuffix("/configure") + "/manifest.json"
        }
        if (!url.substringBefore("?").endsWith("manifest.json")) {
            val query = url.substringAfter("?", missingDelimiterValue = "")
            val path = url.substringBefore("?")
            url = if (query.isEmpty()) "$path/manifest.json" else "$path/manifest.json?$query"
        }
        return url
    }

    fun base(manifestUrl: String): String {
        val noQuery = manifestUrl.substringBefore("#").substringBefore("?")
        return noQuery.removeSuffix("/").removeSuffix("manifest.json").removeSuffix("/")
    }

    fun resource(
        manifestUrl: String,
        resource: String,
        type: String,
        id: String,
        extra: Map<String, String> = emptyMap(),
    ): String {
        val head = "${base(manifestUrl)}/$resource/${encode(type)}/${encode(id)}"
        if (extra.isEmpty()) return "$head.json"
        val extraPath = extra.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return "$head/$extraPath.json"
    }

    fun encode(value: String): String = buildString(value.length) {
        value.forEach { char ->
            if (char.isLetterOrDigit() || char in "-_.~") append(char)
            else append("%" + "%02X".format(char.code))
        }
    }
}
