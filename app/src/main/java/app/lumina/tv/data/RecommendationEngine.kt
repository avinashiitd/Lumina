package app.lumina.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Personalized shelf produced by the on-device Tier 2 Taste Profile Engine.
 * [type] is "all", "movie", or "series" so Mobile filter pills and TV rows handle it uniformly.
 * [reasons] maps Title.id -> concise human-readable match explanation (e.g. "94% match · Sci-Fi & Thriller").
 */
data class RecommendedShelf(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val type: String = "all",
    val items: List<Title>,
    val reasons: Map<String, String> = emptyMap(),
)

/**
 * On-device Tier 1 (multi-genre + metadata reranking) & Tier 2 (behavioral Taste Profile Engine)
 * recommender. Zero external API keys required; runs purely over AppState + enabled Stremio catalogs.
 */
object RecommendationEngine {

    private data class TasteProfile(
        val genreWeights: Map<String, Double>,
        val directorWeights: Map<String, Double>,
        val castWeights: Map<String, Double>,
        val preferredYear: Double?,
        val movieAffinity: Double,
        val seriesAffinity: Double,
        val watchedKeys: Set<String>,
        val inProgressKeys: Set<String>,
        val dislikedKeys: Set<String>,
        val likedKeys: Set<String>,
        val anchorTitle: Title?,
    ) {
        val hasSignal: Boolean
            get() = genreWeights.values.any { it > 0.1 } || anchorTitle != null
    }

    private data class HistorySeed(
        val key: String,
        val type: String,
        val metaId: String,
        val weight: Double,
        val updatedAt: Long,
        val anchorEligible: Boolean,
    )

    /**
     * Tier 1: Multi-genre union + local metadata/taste reranking for DetailsScreen "More like this".
     */
    suspend fun similar(repo: LuminaRepository, title: Title): List<Title> = withContext(Dispatchers.IO) {
        val target = repo.discoverTarget(title.type) ?: return@withContext emptyList()
        val matchedGenres = matchTargetGenres(title.genres, target.genres).take(3)
        if (matchedGenres.isEmpty()) return@withContext emptyList()

        val state = repo.state.value
        val disliked = state.disliked()
        val watched = state.progress().filter { it.watched }.map { itemKey(it.type, it.metaId) }.toSet()
        val taste = buildTasteProfile(repo, state, hydrateMissing = false)

        val candidates = coroutineScope {
            matchedGenres.map { genre ->
                async(Dispatchers.IO) {
                    runCatching {
                        repo.catalog(target.addonId, target.type, target.catalogId, mapOf("genre" to genre))
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
            .distinctBy { itemKey(it.type, it.id) }
            .filter { cand ->
                cand.id != title.id && itemKey(cand.type, cand.id) !in disliked
            }

        if (candidates.isEmpty()) return@withContext emptyList()

        val anchorGenres = title.genres.map { it.norm() }.filter { it.isNotEmpty() }.toSet()
        val primaryGenre = title.genres.firstOrNull()?.norm().orEmpty()
        val anchorDirectors = title.director.map { it.norm() }.filter { it.isNotEmpty() }.toSet()
        val anchorCast = title.cast.take(8).map { it.norm() }.filter { it.isNotEmpty() }.toSet()
        val anchorYear = extractYear(title.year ?: title.released ?: title.releaseInfo)

        val scored = candidates.map { raw ->
            val cand = repo.peekTitle(raw.type, raw.id) ?: raw
            val key = itemKey(cand.type, cand.id)
            var score = 0.0

            // 1. Genre Jaccard overlap (strongest similarity signal)
            val candGenres = cand.genres.map { it.norm() }.filter { it.isNotEmpty() }.toSet()
            if (anchorGenres.isNotEmpty() && candGenres.isNotEmpty()) {
                val intersect = anchorGenres.intersect(candGenres).size
                val union = anchorGenres.union(candGenres).size.coerceAtLeast(1)
                score += 4.5 * (intersect.toDouble() / union.toDouble())
                if (primaryGenre.isNotEmpty() && primaryGenre in candGenres) score += 0.6
            }

            // 2. Director & cast overlap
            if (anchorDirectors.isNotEmpty() && cand.director.isNotEmpty()) {
                val sharedDir = cand.director.count { it.norm() in anchorDirectors }
                score += (sharedDir * 2.0).coerceAtMost(4.0)
            }
            if (anchorCast.isNotEmpty() && cand.cast.isNotEmpty()) {
                val sharedCast = cand.cast.take(8).count { it.norm() in anchorCast }
                score += (sharedCast * 0.8).coerceAtMost(2.4)
            }

            // 3. Era proximity
            val candYear = extractYear(cand.year ?: cand.released ?: cand.releaseInfo)
            if (anchorYear != null && candYear != null) {
                val diff = abs(anchorYear - candYear)
                score += when {
                    diff <= 4 -> 0.9
                    diff <= 8 -> 0.5
                    diff <= 15 -> 0.2
                    else -> 0.0
                }
            }

            // 4. Quality signal from IMDb rating
            val rating = parseImdb(cand.imdbRating)
            if (rating != null) {
                score += ((rating - 5.0).coerceIn(0.0, 4.5) / 4.5) * 1.2
            }

            // 5. Subtle personal taste tie-breaker
            if (taste.hasSignal && candGenres.isNotEmpty()) {
                val tasteBoost = candGenres.sumOf { taste.genreWeights[it] ?: 0.0 } / candGenres.size
                score += tasteBoost.coerceIn(-0.8, 1.0)
            }

            // 6. Demote already-watched items so fresh titles surface first
            if (key in watched) score -= 3.5

            cand to score
        }

        scored.sortedByDescending { it.second }.map { it.first }.take(18)
    }

    /**
     * Tier 2: On-device Taste Profile Engine building personalized Home shelves.
     */
    suspend fun buildHomeShelves(repo: LuminaRepository): List<RecommendedShelf> = withContext(Dispatchers.IO) {
        val state = repo.state.value
        val taste = buildTasteProfile(repo, state, hydrateMissing = true)
        if (!taste.hasSignal) return@withContext emptyList()

        val profileName = state.profile()?.name?.trim().orEmpty()
        val movieTarget = repo.discoverTarget("movie")
        val seriesTarget = repo.discoverTarget("series")
        if (movieTarget == null && seriesTarget == null) return@withContext emptyList()

        val topGenres = taste.genreWeights.entries
            .filter { it.value > 0.15 }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        val excludeKeys = taste.watchedKeys + taste.inProgressKeys + taste.dislikedKeys
        val shelves = mutableListOf<RecommendedShelf>()
        val usedKeys = mutableSetOf<String>()

        // Shelf 1: Top Picks for [Profile]
        if (topGenres.isNotEmpty()) {
            val movieGenres = movieTarget?.let { matchTargetGenres(topGenres, it.genres).take(3) }.orEmpty()
            val seriesGenres = seriesTarget?.let { matchTargetGenres(topGenres, it.genres).take(3) }.orEmpty()

            val pool = coroutineScope {
                val movieJobs = if (movieTarget != null) {
                    movieGenres.map { g ->
                        async(Dispatchers.IO) {
                            runCatching {
                                repo.catalog(movieTarget.addonId, movieTarget.type, movieTarget.catalogId, mapOf("genre" to g))
                            }.getOrDefault(emptyList())
                        }
                    }
                } else emptyList()
                val seriesJobs = if (seriesTarget != null) {
                    seriesGenres.map { g ->
                        async(Dispatchers.IO) {
                            runCatching {
                                repo.catalog(seriesTarget.addonId, seriesTarget.type, seriesTarget.catalogId, mapOf("genre" to g))
                            }.getOrDefault(emptyList())
                        }
                    }
                } else emptyList()
                (movieJobs + seriesJobs).awaitAll().flatten()
            }
                .distinctBy { itemKey(it.type, it.id) }
                .filter { itemKey(it.type, it.id) !in excludeKeys }

            val scored = pool.map { raw ->
                val cand = repo.peekTitle(raw.type, raw.id) ?: raw
                val score = scoreForTaste(cand, taste)
                cand to score
            }.sortedByDescending { it.second }

            val diverse = diversifyByGenre(scored.map { it.first }, maxConsecutive = 3).take(20)
            if (diverse.size >= 4) {
                val scoreById = scored.associate { it.first.id to it.second }
                val maxScore = scored.firstOrNull()?.second?.coerceAtLeast(1.0) ?: 1.0
                val reasons = diverse.associate { item ->
                    val pct = (74 + ((scoreById[item.id] ?: 0.0) / maxScore * 24.0)).roundToInt().coerceIn(72, 98)
                    val matched = item.genres
                        .filter { (taste.genreWeights[it.norm()] ?: 0.0) > 0.1 }
                        .take(2)
                    val reason = if (matched.isNotEmpty()) {
                        "$pct% match · ${matched.joinToString(" & ")}"
                    } else {
                        "$pct% match for you"
                    }
                    item.id to reason
                }
                diverse.forEach { usedKeys.add(itemKey(it.type, it.id)) }
                val heading = if (profileName.isNotBlank() && !profileName.equals("Admin", true)) {
                    "Top Picks for $profileName"
                } else {
                    "Top Picks for You"
                }
                val topDisplayGenres = topGenres.take(2).joinToString(" & ") { g ->
                    g.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                }
                shelves += RecommendedShelf(
                    key = "rec:top_picks",
                    title = heading,
                    subtitle = if (topDisplayGenres.isNotBlank()) "Tailored to your $topDisplayGenres taste" else null,
                    type = "all",
                    items = diverse,
                    reasons = reasons,
                )
            }
        }

        // Shelf 2: Because you watched [Recent Completed / Liked Title]
        val anchor = taste.anchorTitle
        if (anchor != null && anchor.genres.isNotEmpty()) {
            val anchorItems = similar(repo, anchor)
                .filter { itemKey(it.type, it.id) !in excludeKeys && itemKey(it.type, it.id) !in usedKeys }
                .take(18)
            if (anchorItems.size >= 4) {
                anchorItems.forEach { usedKeys.add(itemKey(it.type, it.id)) }
                val reasons = anchorItems.associate { item ->
                    val shared = item.genres.filter { g -> anchor.genres.any { it.equals(g, true) } }.take(2)
                    val label = if (shared.isNotEmpty()) {
                        "Because you watched ${anchor.name} · ${shared.joinToString(" & ")}"
                    } else {
                        "Because you watched ${anchor.name}"
                    }
                    item.id to label
                }
                shelves += RecommendedShelf(
                    key = "rec:because_watched:${anchor.id}",
                    title = "Because you watched ${anchor.name}",
                    subtitle = null,
                    type = anchor.type,
                    items = anchorItems,
                    reasons = reasons,
                )
            }
        }

        // Shelf 3: Hidden Gems in [Top Genre] (IMDb >= 7.4, distinct from shelves above)
        val topGenreNorm = topGenres.firstOrNull()
        if (topGenreNorm != null) {
            val preferredType = if (taste.seriesAffinity > taste.movieAffinity && seriesTarget != null) "series"
            else if (movieTarget != null) "movie"
            else "series"
            val gemTarget = if (preferredType == "series") seriesTarget else movieTarget
            val matchedGenre = gemTarget?.let { matchTargetGenres(listOf(topGenreNorm), it.genres).firstOrNull() }
            if (gemTarget != null && matchedGenre != null) {
                val rawGems = runCatching {
                    repo.catalog(gemTarget.addonId, gemTarget.type, gemTarget.catalogId, mapOf("genre" to matchedGenre))
                }.getOrDefault(emptyList())
                val gems = rawGems
                    .distinctBy { itemKey(it.type, it.id) }
                    .filter { cand ->
                        val k = itemKey(cand.type, cand.id)
                        k !in excludeKeys && k !in usedKeys && (parseImdb(cand.imdbRating) ?: 0.0) >= 7.4
                    }
                    .sortedByDescending { cand ->
                        (parseImdb(cand.imdbRating) ?: 7.0) * 1.4 + scoreForTaste(cand, taste) * 0.5
                    }
                    .take(16)
                if (gems.size >= 5) {
                    val reasons = gems.associate { item ->
                        val ratingText = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "IMDb $it" }
                        item.id to listOfNotNull("Critically acclaimed $matchedGenre", ratingText).joinToString(" · ")
                    }
                    shelves += RecommendedShelf(
                        key = "rec:hidden_gems:$preferredType:$matchedGenre",
                        title = "Hidden Gems in $matchedGenre",
                        subtitle = "Highly rated picks you haven't seen",
                        type = preferredType,
                        items = gems,
                        reasons = reasons,
                    )
                }
            }
        }

        shelves
    }

    private suspend fun buildTasteProfile(
        repo: LuminaRepository,
        state: AppState,
        hydrateMissing: Boolean,
    ): TasteProfile {
        val now = System.currentTimeMillis()
        val progress = state.progress()
        val watchlist = state.watchlist()
        val liked = state.liked()
        val disliked = state.disliked()

        val watchedKeys = progress.filter { it.watched }.map { itemKey(it.type, it.metaId) }.toSet()
        val inProgressKeys = progress.filter { it.stillWatching }.map { itemKey(it.type, it.metaId) }.toSet()

        // Collapse multiple episode progress entries into one signal per metaId.
        val seedsByKey = linkedMapOf<String, HistorySeed>()
        progress
            .groupBy { itemKey(it.type, it.metaId) }
            .forEach { (key, entries) ->
                val latest = entries.maxByOrNull { it.updatedAt } ?: return@forEach
                val daysAgo = ((now - latest.updatedAt).coerceAtLeast(0L) / 86_400_000.0)
                val anyWatched = entries.any { it.watched || it.resumeFraction >= 0.80f }
                val maxFrac = entries.maxOfOrNull { it.resumeFraction } ?: 0f
                val w = when {
                    anyWatched -> 3.0 * exp(-daysAgo / 45.0)
                    maxFrac >= 0.20f -> 1.8 * exp(-daysAgo / 30.0)
                    !latest.upNext && maxFrac < 0.10f && daysAgo > 7.0 -> -0.8
                    else -> 0.5 * exp(-daysAgo / 30.0)
                }
                seedsByKey[key] = HistorySeed(
                    key = key,
                    type = latest.type,
                    metaId = latest.metaId,
                    weight = w,
                    updatedAt = latest.updatedAt,
                    anchorEligible = (anyWatched || maxFrac >= 0.60f) && key !in disliked,
                )
            }

        watchlist.forEach { item ->
            val key = itemKey(item.type, item.metaId)
            val daysAgo = ((now - item.addedAt).coerceAtLeast(0L) / 86_400_000.0)
            val w = 1.5 * exp(-daysAgo / 60.0)
            val existing = seedsByKey[key]
            if (existing != null) {
                seedsByKey[key] = existing.copy(weight = existing.weight + w)
            } else {
                seedsByKey[key] = HistorySeed(key, item.type, item.metaId, w, item.addedAt, anchorEligible = false)
            }
        }

        liked.forEach { key ->
            val parts = key.split("|", limit = 2)
            if (parts.size == 2) {
                val existing = seedsByKey[key]
                if (existing != null) {
                    seedsByKey[key] = existing.copy(weight = existing.weight + 2.5, anchorEligible = true)
                } else {
                    seedsByKey[key] = HistorySeed(key, parts[0], parts[1], 2.5, now, anchorEligible = true)
                }
            }
        }

        disliked.forEach { key ->
            val parts = key.split("|", limit = 2)
            if (parts.size == 2) {
                val existing = seedsByKey[key]
                if (existing != null) {
                    seedsByKey[key] = existing.copy(weight = existing.weight - 3.0, anchorEligible = false)
                } else {
                    seedsByKey[key] = HistorySeed(key, parts[0], parts[1], -3.0, now, anchorEligible = false)
                }
            }
        }

        val topSeeds = seedsByKey.values
            .sortedByDescending { abs(it.weight) }
            .take(14)

        // Resolve metadata from in-memory cache first; optionally hydrate up to 6 missing items in parallel.
        val resolvedTitles = mutableMapOf<String, Title>()
        val missing = mutableListOf<HistorySeed>()
        topSeeds.forEach { seed ->
            val cached = repo.peekTitle(seed.type, seed.metaId)
            if (cached != null && cached.genres.isNotEmpty()) {
                resolvedTitles[seed.key] = cached
            } else if (hydrateMissing && missing.size < 6) {
                missing += seed
            }
        }

        if (hydrateMissing && missing.isNotEmpty()) {
            withTimeoutOrNull(2_800L) {
                coroutineScope {
                    missing.map { seed ->
                        async(Dispatchers.IO) {
                            val meta = runCatching { repo.meta(seed.type, seed.metaId) }.getOrNull()
                            if (meta != null) seed.key to meta else null
                        }
                    }.awaitAll().filterNotNull()
                }
            }?.forEach { (k, t) -> resolvedTitles[k] = t }
        }

        val genreScores = mutableMapOf<String, Double>()
        val directorScores = mutableMapOf<String, Double>()
        val castScores = mutableMapOf<String, Double>()
        var yearWeightedSum = 0.0
        var yearWeightTotal = 0.0
        var movieAffinity = 0.0
        var seriesAffinity = 0.0

        topSeeds.forEach { seed ->
            if (seed.weight > 0.0) {
                if (seed.type.equals("series", true)) seriesAffinity += seed.weight else movieAffinity += seed.weight
            }
            val meta = resolvedTitles[seed.key] ?: return@forEach
            val gCount = meta.genres.size.coerceAtLeast(1)
            meta.genres.forEachIndexed { idx, genre ->
                val norm = genre.norm()
                if (norm.isNotEmpty()) {
                    // Primary genre carries slightly more weight than tertiary genres.
                    val posBoost = if (idx == 0) 1.2 else 1.0
                    genreScores[norm] = (genreScores[norm] ?: 0.0) + (seed.weight * posBoost / gCount)
                }
            }
            meta.director.forEach { dir ->
                val norm = dir.norm()
                if (norm.isNotEmpty()) directorScores[norm] = (directorScores[norm] ?: 0.0) + seed.weight
            }
            meta.cast.take(6).forEach { actor ->
                val norm = actor.norm()
                if (norm.isNotEmpty()) castScores[norm] = (castScores[norm] ?: 0.0) + (seed.weight * 0.4)
            }
            if (seed.weight > 0.0) {
                extractYear(meta.year ?: meta.released ?: meta.releaseInfo)?.let { yr ->
                    yearWeightedSum += yr * seed.weight
                    yearWeightTotal += seed.weight
                }
            }
        }

        val maxGenre = genreScores.values.maxOfOrNull { abs(it) }?.takeIf { it > 0.0 } ?: 1.0
        val normalizedGenres = genreScores.mapValues { (_, v) -> v / maxGenre }

        val anchorTitle = topSeeds
            .filter { it.anchorEligible && it.weight > 0.5 }
            .sortedByDescending { it.updatedAt }
            .firstNotNullOfOrNull { resolvedTitles[it.key]?.takeIf { t -> t.genres.isNotEmpty() } }

        return TasteProfile(
            genreWeights = normalizedGenres,
            directorWeights = directorScores,
            castWeights = castScores,
            preferredYear = if (yearWeightTotal > 0.0) yearWeightedSum / yearWeightTotal else null,
            movieAffinity = movieAffinity,
            seriesAffinity = seriesAffinity,
            watchedKeys = watchedKeys,
            inProgressKeys = inProgressKeys,
            dislikedKeys = disliked,
            likedKeys = liked,
            anchorTitle = anchorTitle,
        )
    }

    private fun scoreForTaste(cand: Title, taste: TasteProfile): Double {
        var score = 0.0
        val genres = cand.genres.map { it.norm() }.filter { it.isNotEmpty() }
        if (genres.isNotEmpty()) {
            val gSum = genres.sumOf { taste.genreWeights[it] ?: 0.0 }
            score += (gSum / genres.size) * 4.0 + (gSum.coerceAtMost(2.5) * 0.6)
        }
        cand.director.forEach { dir ->
            val dw = taste.directorWeights[dir.norm()] ?: 0.0
            if (dw > 0.0) score += (dw * 0.7).coerceAtMost(2.0)
        }
        cand.cast.take(6).forEach { actor ->
            val cw = taste.castWeights[actor.norm()] ?: 0.0
            if (cw > 0.0) score += (cw * 0.4).coerceAtMost(1.2)
        }
        val rating = parseImdb(cand.imdbRating)
        if (rating != null) {
            score += ((rating - 5.0).coerceIn(0.0, 4.5) / 4.5) * 1.6
        }
        val prefYear = taste.preferredYear
        val candYear = extractYear(cand.year ?: cand.released ?: cand.releaseInfo)
        if (prefYear != null && candYear != null) {
            val diff = abs(prefYear - candYear)
            if (diff <= 10.0) score += 0.5 * (1.0 - diff / 10.0)
        }
        // Slight affinity tilt toward user's preferred format (movies vs series)
        val totalAff = taste.movieAffinity + taste.seriesAffinity
        if (totalAff > 0.0) {
            val affRatio = if (cand.type.equals("series", true)) taste.seriesAffinity / totalAff else taste.movieAffinity / totalAff
            score += (affRatio - 0.5) * 0.6
        }
        return score
    }

    /** Ensures no single primary genre dominates more than [maxConsecutive] adjacent cards in a shelf. */
    private fun diversifyByGenre(items: List<Title>, maxConsecutive: Int): List<Title> {
        if (items.size <= maxConsecutive) return items
        val remaining = items.toMutableList()
        val result = mutableListOf<Title>()
        var lastGenre = ""
        var runLength = 0
        while (remaining.isNotEmpty()) {
            val pickIdx = if (runLength >= maxConsecutive && lastGenre.isNotEmpty()) {
                remaining.indexOfFirst { it.genres.firstOrNull()?.norm() != lastGenre }.takeIf { it >= 0 } ?: 0
            } else {
                0
            }
            val chosen = remaining.removeAt(pickIdx)
            result += chosen
            val g = chosen.genres.firstOrNull()?.norm().orEmpty()
            if (g.isNotEmpty() && g == lastGenre) {
                runLength += 1
            } else {
                lastGenre = g
                runLength = 1
            }
        }
        return result
    }

    private fun matchTargetGenres(wanted: List<String>, available: List<String>): List<String> {
        val cleanWanted = wanted.map { it.trim() }.filter { it.isNotEmpty() }
        if (available.isEmpty()) return cleanWanted
        val byLower = available.associateBy { it.norm() }
        return cleanWanted.mapNotNull { w ->
            val norm = w.norm()
            byLower[norm]
                ?: available.firstOrNull { it.norm().contains(norm) || norm.contains(it.norm()) }
        }.distinct()
    }

    private fun parseImdb(raw: String?): Double? =
        raw?.trim()?.substringBefore('/')?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

    private val YEAR_REGEX = Regex("\\b(19|20)\\d{2}\\b")

    private fun extractYear(raw: String?): Int? =
        raw?.let { YEAR_REGEX.find(it)?.value?.toIntOrNull() }

    private fun String.norm(): String = trim().lowercase(Locale.US)

    fun itemKey(type: String, id: String): String = "${type.trim().lowercase(Locale.US)}|${id.trim()}"
}
