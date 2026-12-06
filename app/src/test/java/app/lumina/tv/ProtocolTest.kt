package app.lumina.tv

import app.lumina.tv.data.AddonUrls
import app.lumina.tv.data.AppState
import app.lumina.tv.data.CatalogPref
import app.lumina.tv.data.InstalledAddon
import app.lumina.tv.data.LuminaStore
import app.lumina.tv.data.Profile
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.Settings
import app.lumina.tv.data.StremioJson
import app.lumina.tv.data.WatchItem
import app.lumina.tv.ui.releaseLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProtocolTest {
    @Test
    fun manifestUrlAndResourcePaths() {
        assertEquals(
            "https://v3-cinemeta.strem.io/manifest.json",
            AddonUrls.normalizeManifestUrl("stremio://v3-cinemeta.strem.io/manifest.json"),
        )
        assertEquals(
            "https://example.com/manifest.json",
            AddonUrls.normalizeManifestUrl("https://example.com/configure"),
        )
        assertEquals(
            "https://v3-cinemeta.strem.io",
            AddonUrls.base("https://v3-cinemeta.strem.io/manifest.json"),
        )
        assertEquals(
            "https://v3-cinemeta.strem.io/catalog/movie/top/search=The%20Matrix.json",
            AddonUrls.resource(
                "https://v3-cinemeta.strem.io/manifest.json",
                "catalog",
                "movie",
                "top",
                mapOf("search" to "The Matrix"),
            ),
        )
        assertEquals(
            "https://addon.example/stream/series/tt0903747%3A1%3A1.json",
            AddonUrls.resource("https://addon.example/manifest.json", "stream", "series", "tt0903747:1:1"),
        )
    }

    @Test
    fun parsesMovieSeriesAndStreams() {
        val movie = StremioJson.parseMeta(resource("movie-meta.json"), "movie")
        assertEquals("tt0111161", movie.id)
        assertEquals("The Shawshank Redemption", movie.name)
        assertEquals(listOf("Frank Darabont"), movie.director)
        assertTrue(movie.cast.contains("Tim Robbins"))
        assertEquals("PLl99DlL6b4", movie.trailers.first().source)
        assertEquals("1994", movie.year)
        assertEquals("14 Oct 1994", releaseLabel(movie.released))

        val series = StremioJson.parseMeta(resource("series-meta.json"), "series")
        assertEquals("Breaking Bad", series.name)
        assertTrue(series.videos.size > 60)
        assertEquals("tt0903747:1:1", series.videos.first().id)
        assertEquals(1, series.videos.first().season)
        assertEquals(1, series.videos.first().episode)
        assertEquals("21 Jan 2008", releaseLabel(series.videos.first().released))

        val manifest = StremioJson.parseManifest(
            """
            {
              "id": "org.example.mixed",
              "name": "Mixed",
              "version": "1.2.0",
              "description": "demo",
              "resources": ["catalog", {"name": "stream", "types": ["movie"], "idPrefixes": ["tt"]}],
              "types": ["movie", "series"],
              "catalogs": [
                {"type": "movie", "id": "top", "name": "Popular", "extra": [{"name": "search"}, {"name": "skip"}]},
                {"type": "movie", "id": "year", "name": "New", "extraRequired": ["genre"], "extra": [{"name": "genre", "isRequired": true}]}
              ],
              "behaviorHints": {"p2p": true}
            }
            """.trimIndent(),
        )
        assertTrue(manifest.p2p)
        assertTrue(manifest.supports("stream", "movie", "tt123"))
        assertFalse(manifest.supports("stream", "series", "tt123"))
        assertFalse(manifest.supports("stream", "movie", "kitsu:1"))
        assertTrue(manifest.catalogs.first { it.id == "top" }.shelfReady)
        assertTrue(manifest.catalogs.first { it.id == "top" }.canSearch)
        assertFalse(manifest.catalogs.first { it.id == "year" }.shelfReady)

        val streams = StremioJson.parseStreams(
            """
            {"streams":[
              {"name":"1080p","title":"Example","url":"https://cdn.example/video.m3u8","behaviorHints":{"proxyHeaders":{"request":{"User-Agent":"Lumina","Referer":"https://cdn.example"}},"notWebReady":false},"subtitles":[{"url":"https://cdn.example/en.srt","lang":"en"}]},
              {"name":"Torrent","infoHash":"abc"}
            ]}
            """.trimIndent(),
        )
        assertEquals("https://cdn.example/video.m3u8", streams[0].directUrl)
        assertEquals("Lumina", streams[0].headers["User-Agent"])
        assertEquals("https://cdn.example/en.srt", streams[0].subtitles.single().url)
        assertNull(streams[1].directUrl)
        assertEquals("abc", streams[1].infoHash)
    }

    @Test
    fun libraryRoundTripKeepsProfileAddonAndProgress() {
        val manifest = """{"id":"com.linvo.cinemeta","name":"Cinemeta","version":"1","resources":["catalog"],"types":["movie"],"catalogs":[{"type":"movie","id":"top","name":"Popular"}]}"""
        val profile = Profile(
            "p1",
            "Home",
            null,
            "#FFE6B15A",
            Settings(autoplayNext = false, subtitleBackground = "none"),
        )
        val original = AppState(
            profiles = listOf(profile),
            activeProfileId = "p1",
            addonsByProfile = mapOf(
                "p1" to listOf(
                    InstalledAddon(
                        transportUrl = AddonUrls.CINEMETA,
                        manifestJson = manifest,
                        enabled = true,
                        order = 0,
                        catalogs = listOf(CatalogPref("movie|top", hidden = true, order = 0)),
                    ),
                ),
            ),
            progressByProfile = mapOf(
                "p1" to listOf(
                    ProgressEntry("tt1", "movie", "Example", null, null, "tt1", null, null, null, 20_000, 100_000, 5),
                ),
            ),
            watchlistByProfile = mapOf("p1" to listOf(WatchItem("tt1", "movie", "Example", null, null, "1999", 9))),
        )
        val file = File.createTempFile("lumina", ".json")
        val store = LuminaStore(file)
        store.write(original)
        val loaded = store.read()
        assertEquals("Home", loaded.profile()?.name)
        assertFalse(loaded.settings().autoplayNext)
        assertEquals("none", loaded.settings().subtitleBackground)
        assertEquals("com.linvo.cinemeta", loaded.addons().single().manifest().id)
        assertTrue(loaded.addons().single().catalogs.single().hidden)
        assertEquals(1, loaded.continueWatching().size)
        assertEquals("Example", loaded.watchlist().single().name)
        assertTrue(loaded.continueWatching().single().stillWatching)
    }

    @Test
    fun libraryStoreRecoversFromTruncatedPrimaryUsingBackup() {
        val dir = java.nio.file.Files.createTempDirectory("lumina-recovery").toFile()
        val file = File(dir, "lumina-state.json")
        val store = LuminaStore(file)
        val first = AppState(
            profiles = listOf(Profile("p1", "TestUser", null, "#FFE6B15A")),
            activeProfileId = "p1",
        )
        val second = first.copy(
            profiles = listOf(Profile("p1", "TestUser", null, "#FFE6B15A", Settings(autoplayFirstStream = true))),
        )
        // First write populates primary; second write rotates primary -> .bak and updates primary.
        store.write(first)
        store.write(second)

        // Simulate sudden power loss leaving a 0-byte primary file.
        file.writeText("")
        val recovered = store.read()
        assertEquals("TestUser", recovered.profile()?.name)
        // Primary file should be healed automatically on read.
        assertTrue(file.length() > 10L)
        dir.deleteRecursively()
    }

    private fun resource(name: String): String =
        javaClass.classLoader!!.getResource(name)!!.readText()
}
