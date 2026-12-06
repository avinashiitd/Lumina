package app.lumina.tv

import app.lumina.tv.data.DevicePlaybackProfile
import app.lumina.tv.data.StremioJson
import app.lumina.tv.data.StreamSource
import app.lumina.tv.data.SubtitleSource
import app.lumina.tv.data.streamDeviceScore
import app.lumina.tv.data.streamHeading
import app.lumina.tv.data.streamPropertyLabels
import app.lumina.tv.data.streamReleaseName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFactsTest {
    @Test
    fun torrentioRowShowsQualitySizeAndTags() {
        val parsed = StremioJson.parseStreams(
            """
            {"streams":[{
              "name":"Torrentio\n4K",
              "title":"Show.2160p.DV.HDR.WEB-DL.DDP5.1.Atmos.HEVC\n👤 85 💾 4.21 GB ⚙️ 1337x",
              "url":"https://cdn.example/a.mkv",
              "behaviorHints":{"videoSize":4210000000,"filename":"Show.2160p.DV.HDR.WEB-DL.Atmos.HEVC.mkv"}
            }]}
            """.trimIndent(),
        ).single()
        assertEquals(4_210_000_000L, parsed.videoSizeBytes)
        assertEquals(
            listOf("4K", "4.21 GB", "DV", "HDR", "HEVC", "Atmos", "WEB-DL", "1337x"),
            streamPropertyLabels(
                name = parsed.name,
                title = parsed.title,
                description = parsed.description,
                filename = parsed.filename,
                videoSizeBytes = parsed.videoSizeBytes,
                addonName = "Torrentio",
            ),
        )
        assertEquals("Torrentio", streamHeading("Torrentio", parsed.name))
        assertEquals("Show.2160p.DV.HDR.WEB-DL.Atmos.HEVC.mkv", streamReleaseName(parsed.title, parsed.description, parsed.filename))
    }

    @Test
    fun nameQualityWinsAndPlainNamesStay() {
        assertEquals(
            listOf("1080p", "WEB"),
            streamPropertyLabels(
                name = "Torrentio\n1080p",
                title = null,
                description = null,
                filename = "Movie.720p.WEB.mkv",
                videoSizeBytes = null,
            ),
        )
        assertEquals("MediaFusion", streamHeading("MediaFusion", "MediaFusion | 1080p"))
        assertEquals("Torrentio   ·   YTS", streamHeading("Torrentio", "YTS"))
        assertEquals("Cinemeta", streamHeading("Cinemeta", "1080p HDR"))
    }

    @Test
    fun sizeComesFromTextBytesOrEitherUnit() {
        assertEquals(
            listOf("4.21 GB"),
            streamPropertyLabels(null, "💾 4,21 GB", null, null, 1_000L),
        )
        assertEquals(
            listOf("850 MB"),
            streamPropertyLabels(null, null, null, null, 850_000_000L),
        )
        assertEquals(
            listOf("4.2 GB"),
            streamPropertyLabels(null, null, null, null, 4_210_000_000L),
        )
        assertEquals(
            listOf("20 GB"),
            streamPropertyLabels(null, "20 GB", null, null, null),
        )
        val withSeeders = streamPropertyLabels("720p", "Seeders: 12", null, null, null)
        assertEquals(listOf("720p"), withSeeders)
        assertFalse(withSeeders.any { it.contains("seed", ignoreCase = true) })
    }

    @Test
    fun dvdRipIsNotDolbyVision() {
        val labels = streamPropertyLabels(
            name = "Example",
            title = "Webster.DVDRip.DTS-HD.mkv",
            description = null,
            filename = null,
            videoSizeBytes = null,
        )
        assertEquals(listOf("DTS-HD", "DVDRip"), labels)
        assertFalse(labels.contains("DV"))
        assertFalse(labels.contains("DTS"))
        assertEquals(
            "The Example",
            streamReleaseName("👤 4 💾 1 GB\nThe Example", null, null),
        )
    }

    @Test
    fun autoplayPrioritizesNonForcedPreferredSubtitles() {
        val tv = DevicePlaybackProfile(
            supports4K = true,
            supportsHdr = true,
            supportsDolbyVision = false,
            supportsHevc = true,
            supportsAv1 = true,
            downstreamMbps = 300,
            transportLabel = "Wi-Fi",
        )
        val base = StreamSource(
            url = "https://cdn.example/movie.mkv",
            ytId = null,
            externalUrl = null,
            infoHash = null,
            name = "[RD+] Torrentio 4K",
            title = "Movie.2160p.HDR10.WEB-DL.DDP5.1.HEVC\n💾 12 GB",
            description = null,
            headers = emptyMap(),
            subtitles = emptyList(),
            notWebReady = false,
            videoSizeBytes = 12_000_000_000L,
            filename = "Movie.2160p.HDR10.WEB-DL.DDP5.1.HEVC.mkv",
        )
        val forcedOnly = base.copy(
            subtitles = listOf(SubtitleSource("https://cdn.example/en-forced.srt", "eng", "English (Forced)")),
        )
        val fullEnglish = base.copy(
            subtitles = listOf(
                SubtitleSource("https://cdn.example/en-forced.srt", "eng", "English (Forced)"),
                SubtitleSource("https://cdn.example/en.srt", "eng", "English"),
            ),
        )
        val scorePlain = streamDeviceScore(base, tv, preferredSubtitleLang = "en")
        val scoreForced = streamDeviceScore(forcedOnly, tv, preferredSubtitleLang = "en")
        val scoreFull = streamDeviceScore(fullEnglish, tv, preferredSubtitleLang = "en")
        assertTrue(scoreFull > scorePlain)
        assertTrue(scorePlain > scoreForced)

        val polishOnly = base.copy(
            title = "Movie.2160p.HDR10.WEB-DL.DDP5.1.HEVC.PL.Napisy\n💾 14 GB 🇵🇱",
        )
        val polishInline = base.copy(
            subtitles = listOf(SubtitleSource("https://cdn.example/pl.srt", "pol", "Polish")),
        )
        assertTrue(scorePlain > streamDeviceScore(polishOnly, tv, preferredSubtitleLang = "en"))
        assertTrue(scorePlain > streamDeviceScore(polishInline, tv, preferredSubtitleLang = "en"))
    }
}
