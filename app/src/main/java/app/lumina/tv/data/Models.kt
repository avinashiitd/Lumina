package app.lumina.tv.data

data class CatalogExtra(
    val name: String,
    val isRequired: Boolean,
    val options: List<String>,
)

data class CatalogDef(
    val type: String,
    val id: String,
    val name: String,
    val extras: List<CatalogExtra>,
    val requiredExtras: List<String>,
) {
    val key: String get() = "$type|$id"

    fun supports(extra: String): Boolean =
        requiredExtras.any { it == extra } || extras.any { it.name == extra }

    /** Home rows only. Catalogs that need a genre, year, or other extra stay off the shelf. */
    val shelfReady: Boolean get() = requiredExtras.isEmpty()

    val canSearch: Boolean
        get() {
            if (!supports("search")) return false
            return requiredExtras.all { it == "search" }
        }

    val genreOptions: List<String>
        get() = extras.firstOrNull { it.name == "genre" }?.options.orEmpty()

    val genreRequired: Boolean
        get() = requiredExtras.any { it == "genre" }

    val discoverReady: Boolean
        get() = genreOptions.isNotEmpty() && requiredExtras.all { it == "genre" }

    val discoverBrowsable: Boolean
        get() = requiredExtras.all { it == "genre" }
}

data class ResourceSpec(
    val name: String,
    val types: List<String>,
    val idPrefixes: List<String>,
)

data class AddonManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val resources: List<ResourceSpec>,
    val catalogs: List<CatalogDef>,
    val adult: Boolean,
    val p2p: Boolean,
    val configurationRequired: Boolean,
) {
    fun hasResource(resource: String): Boolean =
        resources.any { it.name.equals(resource, ignoreCase = true) }

    fun supports(resource: String, type: String, id: String?): Boolean {
        val specs = resources.filter { it.name.equals(resource, ignoreCase = true) }
        if (specs.isEmpty()) return false
        if (resource.equals("catalog", ignoreCase = true)) return true
        return specs.any { spec ->
            val typeOk = spec.types.isEmpty() || spec.types.any { it.equals(type, ignoreCase = true) }
            val idOk = id == null || spec.idPrefixes.isEmpty() || spec.idPrefixes.any { prefix -> id.startsWith(prefix) }
            typeOk && idOk
        }
    }
}

data class Trailer(val source: String, val type: String?)

data class MetaLink(val name: String, val category: String, val url: String)

data class Episode(
    val id: String,
    val title: String?,
    val overview: String?,
    val thumbnail: String?,
    val season: Int?,
    val episode: Int?,
    val released: String?,
)

data class Title(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val year: String? = null,
    val released: String? = null,
    val imdbRating: String? = null,
    val contentRating: String? = null,
    val genres: List<String> = emptyList(),
    val runtime: String? = null,
    val cast: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val trailers: List<Trailer> = emptyList(),
    val videos: List<Episode> = emptyList(),
    val awards: String? = null,
    val links: List<MetaLink> = emptyList(),
) {
    fun detailLine(): String = listOfNotNull(
        year?.takeIf { it.isNotBlank() } ?: releaseInfo?.takeIf { it.isNotBlank() },
        imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
        runtime?.takeIf { it.isNotBlank() },
    ).joinToString("   ·   ")
}

data class SubtitleSource(
    val url: String,
    val lang: String,
    val label: String,
)

data class StreamSource(
    val url: String?,
    val ytId: String?,
    val externalUrl: String?,
    val infoHash: String?,
    val name: String?,
    val title: String?,
    val description: String?,
    val headers: Map<String, String>,
    val subtitles: List<SubtitleSource>,
    val notWebReady: Boolean,
    val videoSizeBytes: Long? = null,
    val filename: String? = null,
) {
    val directUrl: String?
        get() = url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}

data class StreamOffer(
    val addonName: String,
    val source: StreamSource,
)

data class VideoRef(
    val videoId: String,
    val title: String?,
    val season: Int?,
    val episode: Int?,
)

data class PlaybackRequest(
    val url: String,
    val headers: Map<String, String>,
    val title: String,
    val videoTitle: String?,
    val subtitles: List<SubtitleSource>,
    val resumeMs: Long,
    val metaId: String,
    val type: String,
    val videoId: String,
    val poster: String?,
    val background: String?,
    val season: Int?,
    val episode: Int?,
    val upcoming: List<VideoRef>,
    val fallbacks: List<DirectSource> = emptyList(),
    val contentRating: String? = null,
    val year: String? = null,
    val autoSelected: Boolean = false,
)

data class DirectSource(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

fun Title.orderedEpisodes(): List<Episode> =
    videos.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }, { it.released.orEmpty() }))

fun Title.upcomingAfter(videoId: String): List<VideoRef> {
    val ordered = orderedEpisodes()
    val index = ordered.indexOfFirst { it.id == videoId }
    if (index < 0) return emptyList()
    return ordered.drop(index + 1).map { VideoRef(it.id, it.title, it.season, it.episode) }
}

fun Title.defaultEpisode(preferVideoId: String?): Episode? {
    val ordered = orderedEpisodes()
    if (ordered.isEmpty()) return null
    if (preferVideoId != null) {
        ordered.firstOrNull { it.id == preferVideoId }?.let { return it }
    }
    return ordered.firstOrNull { (it.season ?: 1) > 0 } ?: ordered.first()
}
