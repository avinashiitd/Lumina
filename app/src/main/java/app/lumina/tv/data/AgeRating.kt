package app.lumina.tv.data

import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal data class CertificateHit(
    val objectType: String,
    val title: String,
    val year: Int?,
    val certification: String?,
)

internal fun mpaToken(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val compact = raw.uppercase().replace(Regex("[^A-Z0-9]"), "")
    return when (compact) {
        "G" -> "G"
        "PG" -> "PG"
        "PG13" -> "PG-13"
        "R" -> "R"
        "NC17" -> "NC-17"
        "TVY" -> "TV-Y"
        "TVY7" -> "TV-Y7"
        "TVY7FV" -> "TV-Y7-FV"
        "TVG" -> "TV-G"
        "TVPG" -> "TV-PG"
        "TV14" -> "TV-14"
        "TVMA" -> "TV-MA"
        else -> null
    }
}

internal fun certificateFromMeta(item: JSONObject): String? {
    val extras = item.optJSONObject("app_extras")
    val direct = listOf(
        extras?.optClean("certification"),
        item.optClean("certification"),
        item.optClean("contentRating"),
        item.optClean("mpaa"),
        item.optClean("ageRating"),
    )
    direct.firstNotNullOfOrNull { mpaToken(it) }?.let { return it }
    val rows = listOfNotNull(item.optJSONArray("contentRatings"), extras?.optJSONArray("certifications"))
    for (array in rows) {
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index) ?: continue
            val country = row.optClean("country") ?: row.optClean("region")
            if (country != null && !country.equals("US", true) && !country.equals("USA", true)) continue
            mpaToken(row.optClean("rating") ?: row.optClean("certification"))?.let { return it }
        }
    }
    return null
}

internal fun pickCertificate(type: String, name: String, year: String?, hits: List<CertificateHit>): String? {
    val want = if (type.equals("movie", true)) "MOVIE" else "SHOW"
    val title = name.trim()
    if (title.isEmpty()) return null
    val wantedYear = Regex("\\d{4}").find(year.orEmpty())?.value?.toIntOrNull()
    val same = hits.filter { hit ->
        hit.objectType.equals(want, true) &&
            hit.title.equals(title, true) &&
            mpaToken(hit.certification) != null
    }
    if (same.isEmpty()) return null
    val chosen = if (wantedYear == null) same.first() else same.firstOrNull { it.year == wantedYear } ?: return null
    return mpaToken(chosen.certification)
}

internal fun parseJustWatch(body: String): List<CertificateHit> {
    val edges = runCatching {
        JSONObject(body)
            .optJSONObject("data")
            ?.optJSONObject("popularTitles")
            ?.optJSONArray("edges")
    }.getOrNull() ?: return emptyList()
    return buildList {
        for (index in 0 until edges.length()) {
            val node = edges.optJSONObject(index)?.optJSONObject("node") ?: continue
            val content = node.optJSONObject("content") ?: continue
            val title = content.optClean("title") ?: continue
            add(
                CertificateHit(
                    objectType = node.optClean("objectType").orEmpty(),
                    title = title,
                    year = content.optIntOrNull("originalReleaseYear"),
                    certification = content.optClean("ageCertification"),
                ),
            )
        }
    }
}

internal class CertificateLookup(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build(),
    private val cacheFile: File? = null,
) {
    private val cache = ConcurrentHashMap<String, String>()
    private val diskLock = Any()

    init {
        Thread({ loadFromDisk() }, "cert-cache-load").apply {
            isDaemon = true
            start()
        }
    }

    fun cached(id: String): String? = cache[idKey(id)]?.takeIf { it.isNotEmpty() }

    fun remember(id: String, rating: String) {
        val token = mpaToken(rating) ?: return
        if (id.isNotBlank()) {
            val prev = cache.put(idKey(id), token)
            if (prev != token) {
                Thread({ persistToDisk() }, "cert-cache-save").apply {
                    isDaemon = true
                    start()
                }
            }
        }
    }

    fun lookup(type: String, name: String, year: String?, id: String): String? {
        cached(id)?.let { return it }
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.equals("Untitled", true)) return null
        val queryKey = "q:${type.trim().lowercase()}|${trimmed.lowercase()}|${Regex("\\d{4}").find(year.orEmpty())?.value.orEmpty()}"
        cache[queryKey]?.let { stored ->
            if (stored.isNotEmpty()) remember(id, stored)
            return stored.takeIf { it.isNotEmpty() }
        }
        val body = fetch(trimmed) ?: return null
        val rating = pickCertificate(type, trimmed, year, parseJustWatch(body)).orEmpty()
        cache[queryKey] = rating
        if (rating.isNotEmpty()) {
            cache[idKey(id)] = rating
        }
        persistToDisk()
        return rating.takeIf { it.isNotEmpty() }
    }

    private fun loadFromDisk() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        runCatching {
            val json = JSONObject(file.readText())
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                cache[key] = json.optString(key, "")
            }
        }
    }

    private fun persistToDisk() {
        val file = cacheFile ?: return
        synchronized(diskLock) {
            runCatching {
                if (cache.size > MAX_PERSISTED_ENTRIES) {
                    val keep = cache.entries.take(MAX_PERSISTED_ENTRIES / 2).associate { it.key to it.value }
                    cache.clear()
                    cache.putAll(keep)
                }
                val json = JSONObject()
                cache.forEach { (k, v) -> json.put(k, v) }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(json.toString())
                    tmp.delete()
                }
            }
        }
    }

    private fun fetch(title: String): String? {
        val payload = JSONObject()
            .put("query", QUERY)
            .put("variables", JSONObject().put("s", title))
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("Accept", "application/json")
            .header("User-Agent", AddonClient.USER_AGENT)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()?.takeIf { it.length < 200_000 }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun idKey(id: String) = "id:$id"

    private companion object {
        const val MAX_PERSISTED_ENTRIES = 1200
        const val ENDPOINT = "https://apis.justwatch.com/graphql"
        const val QUERY =
            "query(\$s:String!){ popularTitles(country:\"US\", language:\"en\", first:8, filter:{searchQuery:\$s}) { edges { node { objectType content(country:\"US\", language:\"en\") { title ageCertification originalReleaseYear } } } } }"
    }
}
