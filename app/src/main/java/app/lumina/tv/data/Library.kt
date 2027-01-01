package app.lumina.tv.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class Settings(
    val autoplayNext: Boolean = true,
    val autoplayFirstStream: Boolean = false,
    val subtitleLang: String = "en",
    val openSubtitles: Boolean = true,
    val allowAdult: Boolean = false,
    val audioLang: String = "",
    val audioGainDb: Int = 0,
    val playbackSpeed: Float = 1f,
    val resizeMode: String = "fit",
    val askWhoOnStart: Boolean = false,
    val streamFallback: Boolean = true,
    val subtitleScale: Float = 1f,
    val subtitleBackground: String = "black",
    val cleanSdh: Boolean = false,
    val bingeSeconds: Int = 8,
    val posterScale: String = "regular",
    val bufferProfile: String = "standard",
    val tunneledPlayback: Boolean = false,
    val audioOffsetMs: Int = 0,
    val autoSwitchForSubtitles: Boolean = true,
    val subtitleBottomPercent: Int = 5,
    val nextEpisodeTriggerMode: String = "time",
    val nextEpisodeTriggerValue: Int = 120,
)

data class Profile(
    val id: String,
    val name: String,
    val pinHash: String?,
    val colorHex: String,
    val settings: Settings = Settings(),
)

data class CatalogPref(
    val key: String,
    val hidden: Boolean,
    val order: Int,
)

data class InstalledAddon(
    val transportUrl: String,
    val manifestJson: String,
    val enabled: Boolean,
    val order: Int,
    val catalogs: List<CatalogPref>,
) {
    @Transient
    private var cachedManifest: AddonManifest? = null

    fun manifest(): AddonManifest =
        cachedManifest ?: StremioJson.parseManifest(manifestJson).also { cachedManifest = it }
}

data class ProgressEntry(
    val metaId: String,
    val type: String,
    val name: String,
    val poster: String?,
    val background: String?,
    val videoId: String,
    val videoTitle: String?,
    val season: Int?,
    val episode: Int?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val lastUrl: String? = null,
    val watched: Boolean = false,
    val upNext: Boolean = false,
) {
    val resumeFraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    val stillWatching: Boolean
        get() = !watched && (upNext || (positionMs > 15_000L && (durationMs <= 0L || positionMs < durationMs * 0.9)))
}

data class WatchItem(
    val metaId: String,
    val type: String,
    val name: String,
    val poster: String?,
    val background: String?,
    val year: String?,
    val addedAt: Long,
    val listName: String = "Watchlist",
)

data class AppState(
    val profiles: List<Profile> = emptyList(),
    val activeProfileId: String? = null,
    val addonsByProfile: Map<String, List<InstalledAddon>> = emptyMap(),
    val progressByProfile: Map<String, List<ProgressEntry>> = emptyMap(),
    val watchlistByProfile: Map<String, List<WatchItem>> = emptyMap(),
    val likedByProfile: Map<String, Set<String>> = emptyMap(),
    val dislikedByProfile: Map<String, Set<String>> = emptyMap(),
) {
    fun profile(): Profile? = profiles.firstOrNull { it.id == activeProfileId }

    fun settings(): Settings = profile()?.settings ?: Settings()

    fun addons(): List<InstalledAddon> =
        activeProfileId?.let { addonsByProfile[it] }.orEmpty().sortedBy { it.order }

    fun progress(): List<ProgressEntry> =
        activeProfileId?.let { progressByProfile[it] }.orEmpty()

    fun watchlist(): List<WatchItem> =
        activeProfileId?.let { watchlistByProfile[it] }.orEmpty().sortedByDescending { it.addedAt }

    fun liked(): Set<String> =
        activeProfileId?.let { likedByProfile[it] }.orEmpty()

    fun disliked(): Set<String> =
        activeProfileId?.let { dislikedByProfile[it] }.orEmpty()

    fun continueWatching(): List<ProgressEntry> =
        progress()
            .filter { it.stillWatching }
            .sortedByDescending { it.updatedAt }
            .distinctBy { "${it.type}|${it.metaId}" }

    fun withAddons(list: List<InstalledAddon>): AppState {
        val id = activeProfileId ?: return this
        return copy(addonsByProfile = addonsByProfile + (id to list))
    }

    fun withProgress(list: List<ProgressEntry>): AppState {
        val id = activeProfileId ?: return this
        return copy(progressByProfile = progressByProfile + (id to list))
    }

    fun withWatchlist(list: List<WatchItem>): AppState {
        val id = activeProfileId ?: return this
        return copy(watchlistByProfile = watchlistByProfile + (id to list))
    }

    fun withLiked(set: Set<String>): AppState {
        val id = activeProfileId ?: return this
        return copy(likedByProfile = likedByProfile + (id to set))
    }

    fun withDisliked(set: Set<String>): AppState {
        val id = activeProfileId ?: return this
        return copy(dislikedByProfile = dislikedByProfile + (id to set))
    }
}

object ProfilePins {
    fun hash(profileId: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$profileId:$pin".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

object LuminaColors {
    val palette = listOf(
        "#FFE6B15A",
        "#FF7EB6FF",
        "#FFE07A7A",
        "#FF7DCEA0",
        "#FFC39BD3",
        "#FFF0B27A",
    )
}

class LuminaStore(
    private val file: File,
    private val backupPrefs: SharedPreferences? = null,
) {
    private val ioLock = Any()
    private val backupFile = File(file.parentFile, file.name + ".bak")
    private val tmpFile = File(file.parentFile, file.name + ".tmp")

    fun read(): AppState = synchronized(ioLock) {
        // 1. Primary state file
        readValidFile(file)?.let { (raw, state) ->
            // Ensure existing installs upgraded to v2.5.1 immediately get a backup & mirror.
            if (!backupFile.exists()) {
                runCatching { writeDurable(backupFile, raw) }
            }
            val prefs = backupPrefs
            if (prefs != null && !prefs.contains(PREF_KEY)) {
                runCatching { prefs.edit().putString(PREF_KEY, raw).commit() }
            }
            return state
        }

        // 2. Rolling verified backup (.bak)
        readValidFile(backupFile)?.let { (raw, state) ->
            runCatching { writeDurable(file, raw) }
            return state
        }

        // 3. Leftover staging file (.tmp) if power failed after fsync but before rename
        readValidFile(tmpFile)?.let { (raw, state) ->
            runCatching { writeDurable(file, raw) }
            runCatching { writeDurable(backupFile, raw) }
            return state
        }

        // 4. Independent SharedPreferences mirror (survives filesDir corruption)
        readValidPrefs()?.let { (raw, state) ->
            runCatching { writeDurable(file, raw) }
            runCatching { writeDurable(backupFile, raw) }
            return state
        }

        return AppState()
    }

    fun write(state: AppState, mirrorCritical: Boolean = true) = synchronized(ioLock) {
        val directory = file.parentFile
        if (directory != null && !directory.exists()) directory.mkdirs()

        val payload = encode(state).toString()

        // Preserve the last known-good primary file in .bak before touching primary.
        if (file.exists()) {
            readValidFile(file)?.let { (previousRaw, _) ->
                runCatching { writeDurable(backupFile, previousRaw) }
            }
        }

        writeDurable(file, payload)

        // Mirror critical user config (profiles, add-ons, settings, watchlist) to SharedPreferences.
        if (mirrorCritical && state.profiles.isNotEmpty()) {
            runCatching {
                backupPrefs?.edit()?.putString(PREF_KEY, payload)?.commit()
            }
        }
    }

    private fun writeDurable(target: File, content: String) {
        val directory = target.parentFile
        if (directory != null && !directory.exists()) directory.mkdirs()
        val bytes = content.toByteArray(Charsets.UTF_8)
        val staging = File(directory, target.name + ".tmp")
        FileOutputStream(staging).use { fos ->
            fos.write(bytes)
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (!staging.renameTo(target)) {
            FileOutputStream(target).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            staging.delete()
        }
    }

    private fun readValidFile(candidate: File): Pair<String, AppState>? {
        if (!candidate.exists() || candidate.length() <= 2L) return null
        return try {
            val raw = candidate.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val decoded = decode(JSONObject(raw))
            if (decoded.profiles.isEmpty()) null else raw to decoded
        } catch (_: Exception) {
            null
        }
    }

    private fun readValidPrefs(): Pair<String, AppState>? {
        val raw = runCatching { backupPrefs?.getString(PREF_KEY, null) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val decoded = decode(JSONObject(raw))
            if (decoded.profiles.isEmpty()) null else raw to decoded
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREF_KEY = "state_json_v1"
        fun encode(state: AppState): JSONObject = JSONObject().apply {
            put("v", 1)
            put("activeProfileId", state.activeProfileId ?: JSONObject.NULL)
            put("profiles", JSONArray().apply { state.profiles.forEach { put(encodeProfile(it)) } })
            put("addons", encodeAddonMap(state.addonsByProfile))
            put("progress", encodeProgressMap(state.progressByProfile))
            put("watchlist", encodeWatchMap(state.watchlistByProfile))
            put("liked", encodeStringSetMap(state.likedByProfile))
            put("disliked", encodeStringSetMap(state.dislikedByProfile))
        }

        fun decode(root: JSONObject): AppState = AppState(
            profiles = root.optJSONArray("profiles").toList { decodeProfile(it) },
            activeProfileId = root.optClean("activeProfileId"),
            addonsByProfile = decodeAddonMap(root.optJSONObject("addons")),
            progressByProfile = decodeProgressMap(root.optJSONObject("progress")),
            watchlistByProfile = decodeWatchMap(root.optJSONObject("watchlist")),
            likedByProfile = decodeStringSetMap(root.optJSONObject("liked")),
            dislikedByProfile = decodeStringSetMap(root.optJSONObject("disliked")),
        )

        private fun encodeStringSetMap(map: Map<String, Set<String>>) = JSONObject().apply {
            map.forEach { (profileId, items) ->
                put(profileId, JSONArray().apply { items.forEach { put(it) } })
            }
        }

        private fun decodeStringSetMap(obj: JSONObject?): Map<String, Set<String>> {
            if (obj == null) return emptyMap()
            return buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = obj.optJSONArray(key)
                    val set = buildSet {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    put(key, set)
                }
            }
        }

        private fun encodeProfile(profile: Profile) = JSONObject().apply {
            put("id", profile.id)
            put("name", profile.name)
            put("pinHash", profile.pinHash ?: JSONObject.NULL)
            put("colorHex", profile.colorHex)
            put("settings", encodeSettings(profile.settings))
        }

        private fun decodeProfile(item: JSONObject): Profile = Profile(
            id = item.optClean("id") ?: "profile",
            name = item.optClean("name") ?: "Profile",
            pinHash = item.optClean("pinHash"),
            colorHex = item.optClean("colorHex") ?: LuminaColors.palette.first(),
            settings = item.optJSONObject("settings")?.let { decodeSettings(it) } ?: Settings(),
        )

        private fun encodeSettings(settings: Settings) = JSONObject().apply {
            put("autoplayNext", settings.autoplayNext)
            put("autoplayFirstStream", settings.autoplayFirstStream)
            put("subtitleLang", settings.subtitleLang)
            put("openSubtitles", settings.openSubtitles)
            put("allowAdult", settings.allowAdult)
            put("audioLang", settings.audioLang)
            put("audioGainDb", settings.audioGainDb.coerceIn(0, 10))
            put("playbackSpeed", settings.playbackSpeed.toDouble())
            put("resizeMode", settings.resizeMode)
            put("askWhoOnStart", settings.askWhoOnStart)
            put("streamFallback", settings.streamFallback)
            put("subtitleScale", settings.subtitleScale.toDouble())
            put("subtitleBackground", settings.subtitleBackground)
            put("cleanSdh", settings.cleanSdh)
            put("bingeSeconds", settings.bingeSeconds)
            put("posterScale", settings.posterScale)
            put("bufferProfile", settings.bufferProfile)
            put("tunneledPlayback", settings.tunneledPlayback)
            put("audioOffsetMs", settings.audioOffsetMs.coerceIn(-500, 500))
            put("autoSwitchForSubtitles", settings.autoSwitchForSubtitles)
            put("subtitleBottomPercent", settings.subtitleBottomPercent.coerceIn(0, 30))
            put("nextEpisodeTriggerMode", if (settings.nextEpisodeTriggerMode == "percent") "percent" else "time")
            put("nextEpisodeTriggerValue", settings.nextEpisodeTriggerValue)
        }

        private fun decodeSettings(item: JSONObject) = Settings(
            autoplayNext = item.optBoolean("autoplayNext", true),
            autoplayFirstStream = item.optBoolean("autoplayFirstStream", false),
            subtitleLang = item.optClean("subtitleLang") ?: "en",
            openSubtitles = item.optBoolean("openSubtitles", true),
            allowAdult = item.optBoolean("allowAdult", false),
            audioLang = item.optClean("audioLang").orEmpty(),
            audioGainDb = item.optInt("audioGainDb", 0).coerceIn(0, 10),
            playbackSpeed = item.optDouble("playbackSpeed", 1.0).toFloat(),
            resizeMode = item.optClean("resizeMode") ?: "fit",
            askWhoOnStart = item.optBoolean("askWhoOnStart", false),
            streamFallback = item.optBoolean("streamFallback", true),
            subtitleScale = item.optDouble("subtitleScale", 1.0).toFloat(),
            subtitleBackground = item.optClean("subtitleBackground") ?: "black",
            cleanSdh = item.optBoolean("cleanSdh", false),
            bingeSeconds = item.optInt("bingeSeconds", 8),
            posterScale = item.optClean("posterScale") ?: "regular",
            bufferProfile = item.optClean("bufferProfile") ?: "standard",
            tunneledPlayback = item.optBoolean("tunneledPlayback", false),
            audioOffsetMs = item.optInt("audioOffsetMs", 0).coerceIn(-500, 500),
            autoSwitchForSubtitles = item.optBoolean("autoSwitchForSubtitles", true),
            subtitleBottomPercent = item.optInt("subtitleBottomPercent", 5).coerceIn(0, 30),
            nextEpisodeTriggerMode = item.optClean("nextEpisodeTriggerMode")?.takeIf { it == "percent" || it == "time" } ?: "time",
            nextEpisodeTriggerValue = item.optInt("nextEpisodeTriggerValue", 120).let { v ->
                if (item.optClean("nextEpisodeTriggerMode") == "percent") v.coerceIn(50, 99) else v.coerceIn(10, 300)
            },
        )

        private fun encodeAddonMap(map: Map<String, List<InstalledAddon>>) = JSONObject().apply {
            map.forEach { (profileId, addons) ->
                put(profileId, JSONArray().apply { addons.forEach { put(encodeAddon(it)) } })
            }
        }

        private fun encodeAddon(addon: InstalledAddon) = JSONObject().apply {
            put("transportUrl", addon.transportUrl)
            put("manifestJson", addon.manifestJson)
            put("enabled", addon.enabled)
            put("order", addon.order)
            put("catalogs", JSONArray().apply {
                addon.catalogs.forEach { pref ->
                    put(JSONObject().apply {
                        put("key", pref.key)
                        put("hidden", pref.hidden)
                        put("order", pref.order)
                    })
                }
            })
        }

        private fun decodeAddonMap(obj: JSONObject?): Map<String, List<InstalledAddon>> {
            if (obj == null) return emptyMap()
            return buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optJSONArray(key).toList { decodeAddon(it) })
                }
            }
        }

        private fun decodeAddon(item: JSONObject): InstalledAddon = InstalledAddon(
            transportUrl = item.optClean("transportUrl").orEmpty(),
            manifestJson = item.optString("manifestJson"),
            enabled = item.optBoolean("enabled", true),
            order = item.optInt("order", 0),
            catalogs = item.optJSONArray("catalogs").toList { pref ->
                CatalogPref(
                    key = pref.optClean("key").orEmpty(),
                    hidden = pref.optBoolean("hidden", false),
                    order = pref.optInt("order", 0),
                )
            },
        )

        private fun encodeProgressMap(map: Map<String, List<ProgressEntry>>) = JSONObject().apply {
            map.forEach { (profileId, entries) ->
                put(profileId, JSONArray().apply { entries.forEach { put(encodeProgress(it)) } })
            }
        }

        private fun encodeProgress(entry: ProgressEntry) = JSONObject().apply {
            put("metaId", entry.metaId)
            put("type", entry.type)
            put("name", entry.name)
            put("poster", entry.poster ?: JSONObject.NULL)
            put("background", entry.background ?: JSONObject.NULL)
            put("videoId", entry.videoId)
            put("videoTitle", entry.videoTitle ?: JSONObject.NULL)
            put("season", entry.season ?: JSONObject.NULL)
            put("episode", entry.episode ?: JSONObject.NULL)
            put("positionMs", entry.positionMs)
            put("durationMs", entry.durationMs)
            put("updatedAt", entry.updatedAt)
            put("lastUrl", entry.lastUrl ?: JSONObject.NULL)
            put("watched", entry.watched)
            put("upNext", entry.upNext)
        }

        private fun decodeProgressMap(obj: JSONObject?): Map<String, List<ProgressEntry>> {
            if (obj == null) return emptyMap()
            return buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optJSONArray(key).toList { decodeProgress(it) })
                }
            }
        }

        private fun decodeProgress(item: JSONObject) = ProgressEntry(
            metaId = item.optClean("metaId").orEmpty(),
            type = item.optClean("type") ?: "movie",
            name = item.optClean("name") ?: "Untitled",
            poster = item.optClean("poster"),
            background = item.optClean("background"),
            videoId = item.optClean("videoId").orEmpty(),
            videoTitle = item.optClean("videoTitle"),
            season = item.optIntOrNull("season"),
            episode = item.optIntOrNull("episode"),
            positionMs = item.optLong("positionMs"),
            durationMs = item.optLong("durationMs"),
            updatedAt = item.optLong("updatedAt"),
            lastUrl = item.optClean("lastUrl"),
            watched = item.optBoolean("watched", false),
            upNext = item.optBoolean("upNext", false),
        )

        private fun encodeWatchMap(map: Map<String, List<WatchItem>>) = JSONObject().apply {
            map.forEach { (profileId, items) ->
                put(profileId, JSONArray().apply { items.forEach { put(encodeWatch(it)) } })
            }
        }

        private fun encodeWatch(item: WatchItem) = JSONObject().apply {
            put("metaId", item.metaId)
            put("type", item.type)
            put("name", item.name)
            put("poster", item.poster ?: JSONObject.NULL)
            put("background", item.background ?: JSONObject.NULL)
            put("year", item.year ?: JSONObject.NULL)
            put("addedAt", item.addedAt)
            put("listName", item.listName)
        }

        private fun decodeWatchMap(obj: JSONObject?): Map<String, List<WatchItem>> {
            if (obj == null) return emptyMap()
            return buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optJSONArray(key).toList { decodeWatch(it) })
                }
            }
        }

        private fun decodeWatch(item: JSONObject) = WatchItem(
            metaId = item.optClean("metaId").orEmpty(),
            type = item.optClean("type") ?: "movie",
            name = item.optClean("name") ?: "Untitled",
            poster = item.optClean("poster"),
            background = item.optClean("background"),
            year = item.optClean("year"),
            addedAt = item.optLong("addedAt"),
            listName = item.optClean("listName") ?: "Watchlist",
        )
    }
}

private fun JSONObject.optLong(key: String): Long {
    if (!has(key) || isNull(key)) return 0L
    return when (val value = opt(key)) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull() ?: 0L
        else -> 0L
    }
}

private fun <T> JSONArray?.toList(map: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.let { add(map(it)) }
        }
    }
}
