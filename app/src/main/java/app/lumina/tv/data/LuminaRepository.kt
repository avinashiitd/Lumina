package app.lumina.tv.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed interface InstallResult {
    data object Installed : InstallResult
    data class Confirm(val url: String, val message: String) : InstallResult
    data class Failed(val message: String) : InstallResult
}

data class DiscoverTarget(
    val addonId: String,
    val type: String,
    val catalogId: String,
    val genres: List<String>,
    val addonName: String = "",
    val catalogName: String = "",
    val genreRequired: Boolean = false,
    val defaultGenre: String? = null,
) {
    val key: String get() = "$addonId|$type|$catalogId|${defaultGenre.orEmpty()}"
    val displayName: String
        get() = catalogName.takeIf { it.isNotBlank() && !it.equals(type, ignoreCase = true) }
            ?: addonName.ifBlank { catalogId }
}

data class DiscoverSection(
    val key: String,
    val label: String,
    val targets: List<DiscoverTarget>,
    val isSports: Boolean = false,
)

class LuminaRepository(
    context: Context,
    private val client: AddonClient = AddonClient(),
) {
    private val appContext = context.applicationContext
    private val store = LuminaStore(
        file = File(appContext.filesDir, "lumina-state.json"),
        backupPrefs = appContext.getSharedPreferences("lumina_state_backup", Context.MODE_PRIVATE),
    )
    private val certificates = CertificateLookup(
        http = client.newClientBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build(),
        cacheFile = File(appContext.cacheDir, "cert-cache.json"),
    )
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(6)
    private val catalogCache = ConcurrentHashMap<String, Pair<Long, List<Title>>>()
    private val metaCache = ConcurrentHashMap<String, Pair<Long, Title>>()
    private val titleSeedCache = ConcurrentHashMap<String, Title>()
    private val inFlightCatalogs = ConcurrentHashMap<String, Deferred<List<Title>>>()
    private val inFlightMetas = ConcurrentHashMap<String, Deferred<Title?>>()
    private val subtitleCache = ConcurrentHashMap<String, Pair<Long, List<SubtitleSource>>>()
    private val recommendationCache = ConcurrentHashMap<String, Pair<Long, List<RecommendedShelf>>>()

    private val cinemetaRaw: String by lazy {
        appContext.assets.open("cinemeta-manifest.json").bufferedReader().use { it.readText() }
    }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AppState> = _state

    @Volatile
    var armedPlayback: PlaybackRequest? = null

    val pendingSearch = MutableStateFlow<String?>(null)

    private fun loadInitialState(): AppState {
        val existing = store.read()
        if (existing.profiles.isNotEmpty()) {
            return if (existing.activeProfileId != null) existing
            else existing.copy(activeProfileId = existing.profiles.first().id)
        }
        val admin = Profile(
            id = UUID.randomUUID().toString(),
            name = "Admin",
            pinHash = null,
            colorHex = LuminaColors.palette.first(),
        )
        val cinemeta = addonFrom(AddonUrls.CINEMETA, cinemetaRaw, order = 0)
        val seeded = AppState(
            profiles = listOf(admin),
            activeProfileId = admin.id,
            addonsByProfile = mapOf(admin.id to listOf(cinemeta)),
        )
        runCatching { store.write(seeded) }
        return seeded
    }

    fun start() {
        scope.launch {
            runCatching { refreshManifests() }
                .onFailure { Log.w(TAG, "Add-on refresh failed", it) }
        }
    }

    suspend fun createProfile(name: String): Profile {
        val clean = name.trim().take(24).ifBlank { "Profile" }
        lateinit var created: Profile
        mutate { state ->
            created = Profile(
                id = UUID.randomUUID().toString(),
                name = clean,
                pinHash = null,
                colorHex = LuminaColors.palette[state.profiles.size % LuminaColors.palette.size],
            )
            val addon = addonFrom(AddonUrls.CINEMETA, cinemetaRaw, order = 0)
            state.copy(
                profiles = state.profiles + created,
                activeProfileId = created.id,
                addonsByProfile = state.addonsByProfile + (created.id to listOf(addon)),
            )
        }
        return created
    }

    suspend fun switchProfile(id: String) = mutate { state ->
        if (state.profiles.none { it.id == id }) state else state.copy(activeProfileId = id)
    }

    suspend fun removeProfile(id: String) = mutate { state ->
        val remaining = state.profiles.filterNot { it.id == id }
        val nextActive = when {
            state.activeProfileId != id -> state.activeProfileId
            else -> remaining.firstOrNull()?.id
        }
        state.copy(
            profiles = remaining,
            activeProfileId = nextActive,
            addonsByProfile = state.addonsByProfile - id,
            progressByProfile = state.progressByProfile - id,
            watchlistByProfile = state.watchlistByProfile - id,
            likedByProfile = state.likedByProfile - id,
            dislikedByProfile = state.dislikedByProfile - id,
        )
    }

    suspend fun renameProfile(name: String) = mutate { state ->
        val id = state.activeProfileId ?: return@mutate state
        val clean = name.trim().take(24)
        if (clean.isBlank()) state
        else state.copy(profiles = state.profiles.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun refreshAddons() {
        scope.launch { runCatching { refreshManifests() } }
    }

    suspend fun similar(title: Title): List<Title> =
        RecommendationEngine.similar(this, title)

    suspend fun personalizedShelves(): List<RecommendedShelf> {
        val state = _state.value
        val sig = listOf(
            state.activeProfileId,
            state.progress().take(12).joinToString(",") { "${it.metaId}:${it.watched}:${it.resumeFraction > 0.2f}" },
            state.watchlist().take(12).joinToString(",") { it.metaId },
            state.liked().size,
            state.liked().hashCode(),
            state.disliked().size,
            state.disliked().hashCode(),
        ).joinToString("|")
        val now = System.currentTimeMillis()
        recommendationCache[sig]?.let { (ts, cached) ->
            if (now - ts < REC_CACHE_MS) return cached
        }
        val built = RecommendationEngine.buildHomeShelves(this)
        if (recommendationCache.size >= 16) recommendationCache.clear()
        recommendationCache[sig] = System.currentTimeMillis() to built
        return built
    }

    suspend fun toggleLike(title: Title) = mutate { state ->
        val key = RecommendationEngine.itemKey(title.type, title.id)
        val current = state.liked()
        val nextLiked = if (key in current) current - key else (current + key)
        val nextDisliked = state.disliked() - key
        recommendationCache.clear()
        state.withLiked(nextLiked).withDisliked(nextDisliked)
    }

    suspend fun toggleDislike(title: Title) = mutate { state ->
        val key = RecommendationEngine.itemKey(title.type, title.id)
        val current = state.disliked()
        val nextDisliked = if (key in current) current - key else (current + key)
        val nextLiked = state.liked() - key
        recommendationCache.clear()
        state.withDisliked(nextDisliked).withLiked(nextLiked)
    }

    suspend fun setPin(pin: String?) = mutate { state ->
        val profile = state.profile() ?: return@mutate state
        val hash = pin?.takeIf { it.length == 4 }?.let { ProfilePins.hash(profile.id, it) }
        state.copy(profiles = state.profiles.map {
            if (it.id == profile.id) it.copy(pinHash = hash) else it
        })
    }

    fun pinMatches(profile: Profile, pin: String): Boolean =
        profile.pinHash != null && profile.pinHash == ProfilePins.hash(profile.id, pin)

    suspend fun updateSettings(block: (Settings) -> Settings) = mutate { state ->
        val profile = state.profile() ?: return@mutate state
        state.copy(profiles = state.profiles.map {
            if (it.id == profile.id) it.copy(settings = block(it.settings)) else it
        })
    }

    suspend fun install(rawUrl: String, confirmed: Boolean): InstallResult = withContext(Dispatchers.IO) {
        val url = runCatching { AddonUrls.normalizeManifestUrl(rawUrl) }.getOrElse {
            return@withContext InstallResult.Failed("That address is not a valid add-on URL.")
        }
        val text = try {
            client.get(url)
        } catch (error: Exception) {
            return@withContext InstallResult.Failed(error.message ?: "Couldn't install that add-on.")
        }
        val manifest = try {
            StremioJson.parseManifest(text)
        } catch (error: Exception) {
            return@withContext InstallResult.Failed(error.message ?: "That URL is not an add-on manifest.")
        }
        if (manifest.configurationRequired && !confirmed) {
            return@withContext InstallResult.Confirm(
                url = url,
                message = "${manifest.name} says it wants a browser configuration. If this is the manifest URL from after that setup, confirm to install it.",
            )
        }
        val allowAdult = _state.value.settings().allowAdult
        if (manifest.adult && !allowAdult) {
            return@withContext InstallResult.Failed("Adult add-ons are off. Turn them on in Settings to install this one.")
        }
        if (manifest.p2p && !confirmed) {
            return@withContext InstallResult.Confirm(
                url = url,
                message = "${manifest.name} says it uses peer-to-peer streams. Your network address can be visible to other people on those streams.",
            )
        }
        mutate { state ->
            val current = state.addons().filterNot { runCatching { it.manifest().id }.getOrNull() == manifest.id }
            val order = (current.maxOfOrNull { it.order } ?: -1) + 1
            state.withAddons(current + addonFrom(url, text, order))
        }
        InstallResult.Installed
    }

    suspend fun setAddonEnabled(manifestId: String, enabled: Boolean) = mutate { state ->
        state.withAddons(state.addons().map { addon ->
            if (safeId(addon) == manifestId) addon.copy(enabled = enabled) else addon
        })
    }

    suspend fun removeAddon(manifestId: String) = mutate { state ->
        state.withAddons(state.addons().filterNot { safeId(it) == manifestId })
    }

    suspend fun moveAddon(manifestId: String, delta: Int) = mutate { state ->
        val list = state.addons().toMutableList()
        val index = list.indexOfFirst { safeId(it) == manifestId }
        val target = index + delta
        if (index < 0 || target !in list.indices) return@mutate state
        val moved = list.removeAt(index)
        list.add(target, moved)
        state.withAddons(list.mapIndexed { order, addon -> addon.copy(order = order) })
    }

    suspend fun moveCatalog(manifestId: String, key: String, delta: Int) = mutate { state ->
        state.withAddons(state.addons().map { addon ->
            if (safeId(addon) != manifestId) return@map addon
            val list = addon.catalogs.sortedBy { it.order }.toMutableList()
            val index = list.indexOfFirst { it.key == key }
            val target = index + delta
            if (index < 0 || target !in list.indices) return@map addon
            val moved = list.removeAt(index)
            list.add(target, moved)
            addon.copy(catalogs = list.mapIndexed { order, pref -> pref.copy(order = order) })
        })
    }

    suspend fun setCatalogHidden(manifestId: String, key: String, hidden: Boolean) = mutate { state ->
        state.withAddons(state.addons().map { addon ->
            if (safeId(addon) != manifestId) addon
            else addon.copy(catalogs = addon.catalogs.map { if (it.key == key) it.copy(hidden = hidden) else it })
        })
    }

    fun rememberTitles(titles: List<Title>) {
        if (titles.isEmpty()) return
        if (titleSeedCache.size > 1500) titleSeedCache.clear()
        titles.forEach { title ->
            if (title.id.isNotBlank()) {
                val key = "${title.type}|${title.id}"
                val existing = titleSeedCache[key]
                titleSeedCache[key] = if (existing == null) title else richer(existing, title)
            }
        }
    }

    fun peekTitle(type: String, id: String): Title? {
        val metaKey = "${_state.value.activeProfileId}|$type|$id"
        metaCache[metaKey]?.second?.let { return attachCachedCertificate(it) }
        titleSeedCache["$type|$id"]?.let { return attachCachedCertificate(it) }
        val state = _state.value
        state.watchlist().firstOrNull { it.type == type && it.metaId == id }?.let { w ->
            return attachCachedCertificate(
                Title(
                    id = w.metaId,
                    type = w.type,
                    name = w.name,
                    poster = w.poster,
                    background = w.background,
                    year = w.year,
                ),
            )
        }
        state.progress().firstOrNull { it.type == type && it.metaId == id }?.let { p ->
            return attachCachedCertificate(
                Title(
                    id = p.metaId,
                    type = p.type,
                    name = p.name,
                    poster = p.poster,
                    background = p.background,
                ),
            )
        }
        return null
    }

    suspend fun catalog(addonId: String, type: String, catalogId: String, extra: Map<String, String>): List<Title> {
        val addon = visibleAddons().firstOrNull { safeId(it) == addonId }
            ?: throw AddonException("That catalog is not installed.")
        val cacheKey = listOf(_state.value.activeProfileId, addon.transportUrl, type, catalogId, extra.toString()).joinToString("|")
        val cached = catalogCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.first < CACHE_MS) return cached.second
        val existing = inFlightCatalogs[cacheKey]
        if (existing != null) return existing.await()
        val deferred = scope.async(Dispatchers.IO) {
            val url = AddonUrls.resource(addon.transportUrl, "catalog", type, catalogId, extra)
            val titles = StremioJson.parseCatalog(client.get(url), type).filter { it.id.isNotBlank() }
            if (catalogCache.size >= 120) catalogCache.clear()
            catalogCache[cacheKey] = System.currentTimeMillis() to titles
            rememberTitles(titles)
            titles
        }
        deferred.invokeOnCompletion { inFlightCatalogs.remove(cacheKey, deferred) }
        val raced = inFlightCatalogs.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            deferred.cancel()
            return raced.await()
        }
        return deferred.await()
    }

    suspend fun search(query: String): List<Title> = withContext(Dispatchers.IO) {
        val targets = visibleAddons().flatMap { addon ->
            val manifest = runCatching { addon.manifest() }.getOrNull() ?: return@flatMap emptyList()
            manifest.catalogs.filter { it.canSearch }.take(4).map { addon to it }
        }.take(8)
        kotlinx.coroutines.coroutineScope {
            val scope = this
            targets.map { (addon, catalog) ->
                scope.async(Dispatchers.IO) {
                    gate.withPermit {
                        runCatching {
                            catalog(safeId(addon), catalog.type, catalog.id, mapOf("search" to query))
                        }.getOrDefault(emptyList())
                    }
                }
            }.flatMap { it.await() }
        }.distinctBy { "${it.type}|${it.id}" }.take(48)
    }

    fun discoverTarget(type: String): DiscoverTarget? {
        visibleAddons().forEach { addon ->
            val manifest = runCatching { addon.manifest() }.getOrNull() ?: return@forEach
            val hidden = addon.catalogs.filter { it.hidden }.map { it.key }.toSet()
            val catalog = manifest.catalogs.firstOrNull {
                it.type == type && it.discoverReady && it.key !in hidden
            } ?: return@forEach
            return DiscoverTarget(
                addonId = manifest.id,
                type = catalog.type,
                catalogId = catalog.id,
                genres = catalog.genreOptions,
                addonName = manifest.name,
                catalogName = catalog.name,
                genreRequired = catalog.genreRequired,
            )
        }
        return null
    }

    fun discoverSections(): List<DiscoverSection> {
        val movieTargets = mutableListOf<DiscoverTarget>()
        val seriesTargets = mutableListOf<DiscoverTarget>()
        val sportsTargets = mutableListOf<DiscoverTarget>()
        val otherTargets = linkedMapOf<String, MutableList<DiscoverTarget>>()

        visibleAddons().forEach { addon ->
            val manifest = runCatching { addon.manifest() }.getOrNull() ?: return@forEach
            val hidden = addon.catalogs.filter { it.hidden }.map { it.key }.toSet()
            val manifestIsSports = SPORTS_REGEX.containsMatchIn("${manifest.id} ${manifest.name} ${manifest.description}")

            manifest.catalogs.forEach { catalog ->
                if (!catalog.discoverBrowsable || catalog.key in hidden) return@forEach
                val typeLower = catalog.type.lowercase()
                val catalogIsSports = typeLower in SPORTS_TYPES ||
                    SPORTS_REGEX.containsMatchIn("${catalog.id} ${catalog.name}")
                val baseTarget = DiscoverTarget(
                    addonId = manifest.id,
                    type = catalog.type,
                    catalogId = catalog.id,
                    genres = catalog.genreOptions,
                    addonName = manifest.name,
                    catalogName = catalog.name,
                    genreRequired = catalog.genreRequired,
                )

                if (manifestIsSports || catalogIsSports) {
                    sportsTargets += baseTarget
                    return@forEach
                }

                when (typeLower) {
                    "movie" -> if (catalog.genreOptions.isNotEmpty()) movieTargets += baseTarget
                    "series" -> if (catalog.genreOptions.isNotEmpty()) seriesTargets += baseTarget
                    else -> {
                        otherTargets.getOrPut(typeLower) { mutableListOf() } += baseTarget
                        val sportsGenre = catalog.genreOptions.firstOrNull {
                            it.equals("Sports", ignoreCase = true) || SPORTS_REGEX.containsMatchIn(it)
                        }
                        if (sportsGenre != null) {
                            sportsTargets += baseTarget.copy(
                                catalogName = "${baseTarget.displayName} · $sportsGenre",
                                defaultGenre = sportsGenre,
                            )
                        }
                    }
                }
            }
        }

        return buildList {
            if (movieTargets.isNotEmpty()) add(DiscoverSection("movie", "Movies", movieTargets.distinctBy { it.key }))
            if (seriesTargets.isNotEmpty()) add(DiscoverSection("series", "Series", seriesTargets.distinctBy { it.key }))
            if (sportsTargets.isNotEmpty()) add(DiscoverSection("sports", "Sports", sportsTargets.distinctBy { it.key }, isSports = true))
            otherTargets.forEach { (typeKey, list) ->
                if (list.isNotEmpty()) {
                    val label = when (typeKey) {
                        "tv" -> "Live TV"
                        "channel", "channels" -> "Channels"
                        "anime" -> "Anime"
                        else -> typeKey.replaceFirstChar { it.uppercase() }
                    }
                    add(DiscoverSection(typeKey, label, list.distinctBy { it.key }))
                }
            }
        }
    }

    suspend fun meta(type: String, id: String): Title? {
        val cacheKey = "${_state.value.activeProfileId}|$type|$id"
        val now = System.currentTimeMillis()
        metaCache[cacheKey]?.let { (ts, cached) ->
            if (now - ts < CACHE_MS) return attachCachedCertificate(cached)
        }
        val existing = inFlightMetas[cacheKey]
        if (existing != null) return existing.await()
        val deferred = scope.async(Dispatchers.IO) {
            val addons = visibleAddons().filter { addon ->
                runCatching { addon.manifest().supports("meta", type, id) }.getOrDefault(false)
            }.ifEmpty { visibleAddons().filter { runCatching { it.manifest().hasResource("meta") }.getOrDefault(false) } }
            var best: Title? = null
            for (addon in addons) {
                val loaded = gate.withPermit {
                    runCatching {
                        val url = AddonUrls.resource(addon.transportUrl, "meta", type, id)
                        StremioJson.parseMeta(client.get(url), type)
                    }.getOrNull()
                } ?: continue
                val chosen = best?.let { richer(it, loaded) } ?: loaded
                best = chosen
                if (!chosen.description.isNullOrBlank() && chosen.poster != null && (type != "series" || chosen.videos.isNotEmpty())) {
                    break
                }
            }
            attachCachedCertificate(best?.takeIf { it.id.isNotBlank() })?.also {
                if (metaCache.size >= 300) metaCache.clear()
                metaCache[cacheKey] = System.currentTimeMillis() to it
                rememberTitles(listOf(it))
            }
        }
        deferred.invokeOnCompletion { inFlightMetas.remove(cacheKey, deferred) }
        val raced = inFlightMetas.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            deferred.cancel()
            return raced.await()
        }
        return deferred.await()
    }

    fun cachedCertificate(id: String): String? = certificates.cached(id)

    suspend fun certificateFor(type: String, name: String, year: String?, id: String): String? =
        withContext(Dispatchers.IO) {
            certificates.lookup(type, name, year, id)?.also { rating ->
                val metaKey = "${_state.value.activeProfileId}|$type|$id"
                metaCache[metaKey]?.let { (ts, cached) ->
                    if (cached.contentRating.isNullOrBlank()) {
                        metaCache[metaKey] = ts to cached.copy(contentRating = rating)
                    }
                }
                val seedKey = "$type|$id"
                titleSeedCache[seedKey]?.let { seed ->
                    if (seed.contentRating.isNullOrBlank()) {
                        titleSeedCache[seedKey] = seed.copy(contentRating = rating)
                    }
                }
            }
        }

    private fun attachCachedCertificate(title: Title?): Title? {
        title ?: return null
        val known = mpaToken(title.contentRating)
        if (known != null) {
            certificates.remember(title.id, known)
            return title.copy(contentRating = known)
        }
        val cached = certificates.cached(title.id)
        return if (cached == null) title else title.copy(contentRating = cached)
    }

    /** Progressive stream fetcher: emits deduplicated offers as soon as each add-on responds. */
    fun streamsFlow(type: String, id: String): Flow<List<StreamOffer>> = channelFlow {
        val addons = visibleAddons().filter { addon ->
            runCatching { addon.manifest().supports("stream", type, id) }.getOrDefault(false)
        }
        if (addons.isEmpty()) {
            send(emptyList())
            return@channelFlow
        }
        val mergeLock = Mutex()
        val collected = mutableListOf<StreamOffer>()
        kotlinx.coroutines.coroutineScope {
            addons.forEach { addon ->
                launch(Dispatchers.IO) {
                    val batch = gate.withPermit {
                        withTimeoutOrNull(18_000) {
                            runCatching {
                                val url = AddonUrls.resource(addon.transportUrl, "stream", type, id)
                                val name = runCatching { addon.manifest().name }.getOrDefault("Add-on")
                                StremioJson.parseStreams(client.get(url)).map { StreamOffer(name, it) }
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    if (batch.isNotEmpty()) {
                        val snapshot = mergeLock.withLock {
                            collected.addAll(batch)
                            collected
                                .distinctBy { it.source.directUrl ?: it.source.infoHash ?: it.source.externalUrl ?: it.source.title }
                                .sortedWith(
                                    compareBy<StreamOffer> { if (it.source.directUrl == null) 1 else 0 }
                                        .thenByDescending { streamSmoothnessScore(it.source) }
                                        .thenByDescending { streamResolutionRank(it.source) }
                                        .thenByDescending { streamEstimatedBytes(it.source) },
                                )
                        }
                        send(snapshot)
                    }
                }
            }
        }
    }

    suspend fun streams(type: String, id: String): List<StreamOffer> = withContext(Dispatchers.IO) {
        var latest = emptyList<StreamOffer>()
        streamsFlow(type, id).collect { latest = it }
        latest
    }

    suspend fun subtitles(type: String, id: String): List<SubtitleSource> = withContext(Dispatchers.IO) {
        val cacheKey = "${_state.value.activeProfileId}|$type|$id"
        val now = System.currentTimeMillis()
        subtitleCache[cacheKey]?.let { (ts, cached) ->
            if (now - ts < CACHE_MS) return@withContext cached
        }
        val addons = visibleAddons().filter { addon ->
            runCatching { addon.manifest().supports("subtitles", type, id) }.getOrDefault(false)
        }
        val loaded = kotlinx.coroutines.coroutineScope {
            val scope = this
            addons.map { addon ->
                scope.async(Dispatchers.IO) {
                    gate.withPermit {
                        withTimeoutOrNull(6_000) {
                            runCatching {
                                val url = AddonUrls.resource(addon.transportUrl, "subtitles", type, id)
                                StremioJson.parseSubtitles(client.get(url))
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                }
            }.flatMap { it.await() }
        }.distinctBy { it.url }
        if (subtitleCache.size >= 100) subtitleCache.clear()
        subtitleCache[cacheKey] = now to loaded
        loaded
    }

    /** Warms subtitle add-ons in the background while the user picks a stream. */
    fun prefetchSubtitles(type: String, id: String) {
        scope.launch { runCatching { subtitles(type, id) } }
    }

    suspend fun playbackFrom(
        offer: StreamOffer,
        type: String,
        metaId: String,
        name: String,
        poster: String?,
        background: String?,
        videoId: String,
        videoTitle: String?,
        season: Int?,
        episode: Int?,
        resumeMs: Long,
        upcoming: List<VideoRef>,
        fallbacks: List<DirectSource> = emptyList(),
        contentRating: String? = null,
        year: String? = null,
        autoSelected: Boolean = false,
    ): PlaybackRequest {
        val url = offer.source.directUrl ?: throw AddonException("That source has no direct link.")
        // Use prefetched subtitles immediately; give subtitle add-ons up to 1.2s when auto-subtitles are on.
        val subTimeoutMs = if (_state.value.settings().openSubtitles) 1_200L else 450L
        val extra = withTimeoutOrNull(subTimeoutMs) { subtitles(type, videoId) }.orEmpty()
        val rating = mpaToken(contentRating) ?: certificates.cached(metaId)
        if (rating != null) certificates.remember(metaId, rating)
        return PlaybackRequest(
            url = url,
            headers = offer.source.headers,
            title = name,
            videoTitle = videoTitle,
            subtitles = (offer.source.subtitles + extra).distinctBy { it.url },
            resumeMs = resumeMs,
            metaId = metaId,
            type = type,
            videoId = videoId,
            poster = poster,
            background = background,
            season = season,
            episode = episode,
            upcoming = upcoming,
            fallbacks = fallbacks.filter { it.url != url }.distinctBy { it.url }.take(6),
            contentRating = rating,
            year = year,
            autoSelected = autoSelected,
        )
    }

    fun saveProgress(entry: ProgressEntry) {
        scope.launch {
            mutate(mirrorCritical = false) { state ->
                val previous = state.progress().firstOrNull {
                    it.metaId == entry.metaId && it.videoId == entry.videoId
                }
                // A later position from the player must not clear watched already stored for this video.
                val next = if (previous?.watched == true && !entry.watched) entry.copy(watched = true) else entry
                val kept = state.progress().filterNot {
                    (it.metaId == entry.metaId && it.videoId == entry.videoId) ||
                        (it.metaId == entry.metaId && it.upNext)
                }
                state.withProgress(listOf(next) + kept).let { updated ->
                    updated.withProgress(updated.progress().take(200))
                }
            }
        }
    }

    fun queueUpNext(finished: PlaybackRequest, next: VideoRef) {
        scope.launch {
            mutate(mirrorCritical = false) { state ->
                val existing = state.progress().firstOrNull {
                    it.metaId == finished.metaId && it.videoId == next.videoId
                }
                if (existing?.watched == true) return@mutate state
                val entry = ProgressEntry(
                    metaId = finished.metaId,
                    type = finished.type,
                    name = finished.title,
                    poster = finished.poster,
                    background = finished.background,
                    videoId = next.videoId,
                    videoTitle = next.title,
                    season = next.season,
                    episode = next.episode,
                    positionMs = 0L,
                    durationMs = 0L,
                    updatedAt = System.currentTimeMillis() + 1L,
                    lastUrl = null,
                    watched = false,
                    upNext = true,
                )
                val kept = state.progress().filterNot {
                    (it.metaId == finished.metaId && it.videoId == next.videoId) ||
                        (it.metaId == finished.metaId && it.upNext)
                }
                state.withProgress((listOf(entry) + kept).take(200))
            }
        }
    }

    suspend fun removeFromContinueWatching(metaId: String, type: String) = mutate(mirrorCritical = false) { state ->
        state.withProgress(
            state.progress().filterNot { it.metaId == metaId && it.type == type && it.stillWatching },
        )
    }

    suspend fun toggleWatch(title: Title, listName: String = "Watchlist") = mutate { state ->
        val list = listName.trim().ifBlank { "Watchlist" }
        val current = state.watchlist()
        val exists = current.any { it.metaId == title.id && it.type == title.type && it.listName.equals(list, true) }
        val next = if (exists) {
            current.filterNot { it.metaId == title.id && it.type == title.type && it.listName.equals(list, true) }
        } else {
            listOf(watchItem(title, list)) + current
        }
        state.withWatchlist(next.take(300))
    }

    suspend fun addToList(title: Title, listName: String) = mutate { state ->
        val list = listName.trim().ifBlank { return@mutate state }
        val current = state.watchlist()
        if (current.any { it.metaId == title.id && it.type == title.type && it.listName.equals(list, true) }) {
            state
        } else {
            state.withWatchlist((listOf(watchItem(title, list)) + current).take(300))
        }
    }

    suspend fun markWatched(title: Title) = mutate { state ->
        val now = System.currentTimeMillis()
        val existing = state.progress().filter { it.metaId == title.id && it.type == title.type }
        val marked = if (existing.isEmpty()) {
            listOf(
                ProgressEntry(
                    metaId = title.id,
                    type = title.type,
                    name = title.name,
                    poster = title.poster,
                    background = title.background,
                    videoId = title.id,
                    videoTitle = null,
                    season = null,
                    episode = null,
                    positionMs = 1L,
                    durationMs = 1L,
                    updatedAt = now,
                    watched = true,
                ),
            )
        } else {
            existing.map { entry ->
                val duration = entry.durationMs.coerceAtLeast(entry.positionMs).coerceAtLeast(1L)
                entry.copy(watched = true, positionMs = duration, durationMs = duration, updatedAt = now)
            }
        }
        val rest = state.progress().filterNot { it.metaId == title.id && it.type == title.type }
        state.withProgress((marked + rest).take(200))
    }

    private fun watchItem(title: Title, listName: String) = WatchItem(
        metaId = title.id,
        type = title.type,
        name = title.name,
        poster = title.poster,
        background = title.background,
        year = title.year,
        addedAt = System.currentTimeMillis(),
        listName = listName,
    )

    suspend fun clearProgress() = mutate { it.withProgress(emptyList()) }

    suspend fun clearWatchlist() = mutate { it.withWatchlist(emptyList()) }

    private fun visibleAddons(): List<InstalledAddon> {
        val allowAdult = _state.value.settings().allowAdult
        return _state.value.addons().filter { addon ->
            if (!addon.enabled) return@filter false
            val manifest = runCatching { addon.manifest() }.getOrNull() ?: return@filter false
            !manifest.adult || allowAdult
        }
    }

    private suspend fun refreshManifests() {
        val snapshot = _state.value
        snapshot.profiles.forEach { profile ->
            val addons = snapshot.addonsByProfile[profile.id].orEmpty()
            addons.filter { it.enabled }.forEach { addon ->
                val fresh = runCatching { client.get(addon.transportUrl) }.getOrNull() ?: return@forEach
                val manifest = runCatching { StremioJson.parseManifest(fresh) }.getOrNull() ?: return@forEach
                mutate { state ->
                    val list = state.addonsByProfile[profile.id].orEmpty()
                    state.copy(
                        addonsByProfile = state.addonsByProfile + (profile.id to list.map { current ->
                            if (current.transportUrl != addon.transportUrl) current
                            else current.copy(
                                manifestJson = fresh,
                                catalogs = mergeCatalogs(current.catalogs, manifest),
                            )
                        }),
                    )
                }
            }
        }
    }

    private suspend fun mutate(
        mirrorCritical: Boolean = true,
        block: (AppState) -> AppState,
    ): AppState = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = block(_state.value)
            store.write(next, mirrorCritical = mirrorCritical)
            _state.value = next
            next
        }
    }

    private fun addonFrom(url: String, raw: String, order: Int): InstalledAddon {
        val manifest = StremioJson.parseManifest(raw)
        return InstalledAddon(
            transportUrl = url,
            manifestJson = raw,
            enabled = true,
            order = order,
            catalogs = manifest.catalogs.mapIndexed { index, catalog ->
                CatalogPref(key = catalog.key, hidden = false, order = index)
            },
        )
    }

    private fun mergeCatalogs(old: List<CatalogPref>, manifest: AddonManifest): List<CatalogPref> {
        val previous = old.associateBy { it.key }
        return manifest.catalogs.mapIndexed { index, catalog ->
            val kept = previous[catalog.key]
            CatalogPref(key = catalog.key, hidden = kept?.hidden ?: false, order = kept?.order ?: index)
        }.sortedBy { it.order }.mapIndexed { index, pref -> pref.copy(order = index) }
    }

    private fun richer(current: Title, incoming: Title): Title {
        fun pick(a: String?, b: String?) = a?.takeIf { it.isNotBlank() } ?: b
        return current.copy(
            name = if (current.name == "Untitled") incoming.name else current.name,
            poster = pick(current.poster, incoming.poster),
            background = pick(current.background, incoming.background),
            logo = pick(current.logo, incoming.logo),
            description = pick(current.description, incoming.description),
            releaseInfo = pick(current.releaseInfo, incoming.releaseInfo),
            year = pick(current.year, incoming.year),
            released = pick(current.released, incoming.released),
            imdbRating = pick(current.imdbRating, incoming.imdbRating),
            contentRating = pick(current.contentRating, incoming.contentRating),
            runtime = pick(current.runtime, incoming.runtime),
            genres = current.genres.ifEmpty { incoming.genres },
            cast = current.cast.ifEmpty { incoming.cast },
            director = current.director.ifEmpty { incoming.director },
            trailers = current.trailers.ifEmpty { incoming.trailers },
            videos = if (incoming.videos.size > current.videos.size) incoming.videos else current.videos,
        )
    }

    private fun safeId(addon: InstalledAddon): String =
        runCatching { addon.manifest().id }.getOrDefault(addon.transportUrl)

    companion object {
        private const val TAG = "Lumina"
        private const val CACHE_MS = 15 * 60 * 1000L
        private const val REC_CACHE_MS = 10 * 60 * 1000L
        private val SPORTS_TYPES = setOf("sports", "sport", "events", "event", "live")
        private val SPORTS_REGEX = Regex(
            """\b(sports?|live\s*events?|ppv|formula\s*1|f1|motogp|cricket|ipl|football|soccer|premier\s*league|champions\s*league|la\s*liga|nba|nfl|nhl|mlb|ufc|mma|wwe|boxing|tennis|golf|rugby|basketball|baseball|hockey|espn|dazn|bein|sky\s*sports|highlights|replays?)\b""",
            RegexOption.IGNORE_CASE,
        )
    }
}
