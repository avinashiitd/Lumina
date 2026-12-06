package app.lumina.tv.data

import org.json.JSONArray
import org.json.JSONObject

object StremioJson {
    fun parseManifest(text: String): AddonManifest {
        val root = JSONObject(text)
        val id = root.optClean("id") ?: throw IllegalArgumentException("Add-on manifest has no id.")
        val name = root.optClean("name") ?: throw IllegalArgumentException("Add-on manifest has no name.")
        val hints = root.optJSONObject("behaviorHints")
        return AddonManifest(
            id = id,
            name = name,
            version = root.optClean("version") ?: "0",
            description = root.optClean("description").orEmpty(),
            resources = parseResources(root),
            catalogs = parseCatalogs(root.optJSONArray("catalogs")),
            adult = hints?.optBoolean("adult", false) ?: false,
            p2p = hints?.optBoolean("p2p", false) ?: false,
            configurationRequired = hints?.optBoolean("configurationRequired", false) ?: false,
        )
    }

    fun parseCatalog(text: String, fallbackType: String): List<Title> {
        val root = JSONObject(text)
        val metas = root.optJSONArray("metas") ?: return emptyList()
        return buildList {
            for (index in 0 until metas.length()) {
                val item = metas.optJSONObject(index) ?: continue
                add(parseTitle(item, fallbackType))
            }
        }
    }

    fun parseMeta(text: String, fallbackType: String): Title {
        val root = JSONObject(text)
        val meta = if (root.has("meta") && root.opt("meta") is JSONObject) root.getJSONObject("meta") else root
        return parseTitle(meta, fallbackType)
    }

    fun parseStreams(text: String): List<StreamSource> {
        val root = JSONObject(text)
        val streams = root.optJSONArray("streams") ?: return emptyList()
        return buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                add(parseStream(item))
            }
        }
    }

    fun parseSubtitles(text: String): List<SubtitleSource> {
        val root = JSONObject(text)
        val array = root.optJSONArray("subtitles") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                parseSubtitle(array.optJSONObject(index))?.let { add(it) }
            }
        }
    }

    private fun parseResources(root: JSONObject): List<ResourceSpec> {
        val array = root.optJSONArray("resources") ?: return emptyList()
        val defaultTypes = root.optStringList("types")
        val defaultPrefixes = root.optStringList("idPrefixes")
        return buildList {
            for (index in 0 until array.length()) {
                when (val item = array.opt(index)) {
                    is String -> if (item.isNotBlank()) add(ResourceSpec(item, defaultTypes, defaultPrefixes))
                    is JSONObject -> {
                        val name = item.optClean("name") ?: continue
                        val types = if (item.has("types")) item.optStringList("types") else defaultTypes
                        val prefixes = if (item.has("idPrefixes")) item.optStringList("idPrefixes") else defaultPrefixes
                        add(ResourceSpec(name, types, prefixes))
                    }
                }
            }
        }
    }

    private fun parseCatalogs(array: JSONArray?): List<CatalogDef> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val type = item.optClean("type") ?: continue
                val id = item.optClean("id") ?: continue
                val extras = mutableListOf<CatalogExtra>()
                val extraArray = item.optJSONArray("extra")
                if (extraArray != null) {
                    for (extraIndex in 0 until extraArray.length()) {
                        val extra = extraArray.optJSONObject(extraIndex) ?: continue
                        val name = extra.optClean("name") ?: continue
                        extras += CatalogExtra(
                            name = name,
                            isRequired = extra.optBoolean("isRequired", false),
                            options = extra.optStringList("options"),
                        )
                    }
                }
                val required = item.optStringList("extraRequired").toMutableSet()
                extras.filter { it.isRequired }.forEach { required += it.name }
                add(
                    CatalogDef(
                        type = type,
                        id = id,
                        name = item.optClean("name") ?: id,
                        extras = extras,
                        requiredExtras = required.toList(),
                    ),
                )
            }
        }
    }

    private fun parseTitle(item: JSONObject, fallbackType: String): Title {
        val genres = item.optStringList("genres").ifEmpty {
            item.optClean("genre")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        }
        return Title(
            id = item.optClean("id").orEmpty(),
            type = item.optClean("type") ?: fallbackType,
            name = item.optClean("name") ?: item.optClean("title") ?: "Untitled",
            poster = item.optClean("poster"),
            background = item.optClean("background"),
            logo = item.optClean("logo"),
            description = item.optClean("description"),
            releaseInfo = item.optClean("releaseInfo"),
            year = item.optClean("year") ?: item.optClean("releaseInfo")?.take(4),
            released = item.optClean("released"),
            imdbRating = item.optClean("imdbRating"),
            contentRating = certificateFromMeta(item),
            genres = genres,
            runtime = item.optClean("runtime"),
            cast = item.optStringList("cast"),
            director = item.optStringList("director"),
            trailers = parseTrailers(item.optJSONArray("trailers")),
            videos = parseVideos(item.optJSONArray("videos")),
            awards = item.optClean("awards"),
            links = parseLinks(item.optJSONArray("links")),
        )
    }

    private fun parseTrailers(array: JSONArray?): List<Trailer> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val source = item.optClean("source") ?: continue
                add(Trailer(source, item.optClean("type")))
            }
        }
    }

    private fun parseLinks(array: JSONArray?): List<MetaLink> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optClean("name") ?: continue
                add(MetaLink(name, item.optClean("category").orEmpty(), item.optClean("url").orEmpty()))
            }
        }
    }

    private fun parseVideos(array: JSONArray?): List<Episode> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optClean("id") ?: continue
                add(
                    Episode(
                        id = id,
                        title = item.optClean("title") ?: item.optClean("name"),
                        overview = item.optClean("overview") ?: item.optClean("description"),
                        thumbnail = item.optClean("thumbnail"),
                        season = item.optIntOrNull("season"),
                        episode = item.optIntOrNull("episode") ?: item.optIntOrNull("number"),
                        released = item.optClean("released") ?: item.optClean("firstAired"),
                    ),
                )
            }
        }
    }

    private fun parseStream(item: JSONObject): StreamSource {
        val hints = item.optJSONObject("behaviorHints")
        val requestHeaders = hints
            ?.optJSONObject("proxyHeaders")
            ?.optJSONObject("request")
        return StreamSource(
            url = item.optClean("url"),
            ytId = item.optClean("ytId"),
            externalUrl = item.optClean("externalUrl"),
            infoHash = item.optClean("infoHash"),
            name = item.optClean("name"),
            title = item.optClean("title"),
            description = item.optClean("description"),
            headers = requestHeaders?.stringMap().orEmpty(),
            subtitles = parseInlineSubtitles(item.optJSONArray("subtitles")),
            notWebReady = hints?.optBoolean("notWebReady", false) ?: false,
            videoSizeBytes = hints?.optLongOrNull("videoSize") ?: hints?.optLongOrNull("fileSize"),
            filename = hints?.optClean("filename"),
        )
    }

    private fun parseInlineSubtitles(array: JSONArray?): List<SubtitleSource> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                parseSubtitle(array.optJSONObject(index))?.let { add(it) }
            }
        }
    }

    private fun parseSubtitle(item: JSONObject?): SubtitleSource? {
        if (item == null) return null
        val url = item.optClean("url") ?: return null
        val lang = item.optClean("lang") ?: item.optClean("language") ?: item.optClean("id") ?: ""
        val label = item.optClean("name") ?: lang.ifBlank { "Subtitle" }
        return SubtitleSource(url = url, lang = lang, label = label)
    }
}

internal fun JSONObject.optClean(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key)
    val text = when (value) {
        is String -> value
        is Number -> {
            val asDouble = value.toDouble()
            if (asDouble % 1.0 == 0.0) asDouble.toLong().toString() else asDouble.toString()
        }
        else -> return null
    }
    return text.trim().takeIf { it.isNotEmpty() }
}

internal fun JSONObject.optLongOrNull(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    return when (val value = opt(key)) {
        is Number -> value.toLong()
        is String -> value.replace(",", "").toLongOrNull()
        else -> null
    }
}

internal fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return when (val value = opt(key)) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }
}

internal fun JSONObject.optStringList(key: String): List<String> {
    if (!has(key) || isNull(key)) return emptyList()
    return when (val value = opt(key)) {
        is JSONArray -> buildList {
            for (index in 0 until value.length()) {
                when (val item = value.opt(index)) {
                    is String -> if (item.isNotBlank()) add(item.trim())
                    is JSONObject -> item.optClean("name")?.let { add(it) }
                }
            }
        }
        is String -> listOf(value.trim()).filter { it.isNotEmpty() }
        else -> emptyList()
    }
}

internal fun JSONObject.stringMap(): Map<String, String> {
    val keys = keys()
    return buildMap {
        while (keys.hasNext()) {
            val key = keys.next()
            optClean(key)?.let { put(key, it) }
        }
    }
}
