package app.lumina.tv

import app.lumina.tv.data.CertificateHit
import app.lumina.tv.data.StremioJson
import app.lumina.tv.data.mpaToken
import app.lumina.tv.data.parseJustWatch
import app.lumina.tv.data.pickCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgeRatingTest {
    @Test
    fun keepsUsFilmAndTvCertificatesOnly() {
        assertEquals("PG-13", mpaToken("pg13"))
        assertEquals("TV-MA", mpaToken("TV-MA"))
        assertEquals("NC-17", mpaToken("NC-17"))
        assertNull(mpaToken("16"))
        assertNull(mpaToken("A"))
    }

    @Test
    fun prefersAddonMpaTokenOverALocalNumber() {
        val title = StremioJson.parseMeta(
            """
            {"meta":{"id":"tt0903747","type":"series","name":"Breaking Bad","certification":"TV-MA","app_extras":{"certificationLocal":"16"}}}
            """.trimIndent(),
            "series",
        )
        assertEquals("TV-MA", title.contentRating)
    }

    @Test
    fun readsAUsRowFromContentRatings() {
        val title = StremioJson.parseMeta(
            """
            {"meta":{"id":"tt0133093","type":"movie","name":"The Matrix","contentRatings":[{"country":"IN","rating":"A"},{"country":"US","rating":"R"}]}}
            """.trimIndent(),
            "movie",
        )
        assertEquals("R", title.contentRating)
    }

    @Test
    fun picksTheMatchingTitleYearAndType() {
        val hits = listOf(
            CertificateHit("MOVIE", "Carrie", 1976, "R"),
            CertificateHit("MOVIE", "Carrie", 2013, "R"),
            CertificateHit("SHOW", "Carrie", 2026, "TV-MA"),
            CertificateHit("MOVIE", "The Matrix", 1999, "R"),
            CertificateHit("SHOW", "Breaking Bad", 2008, "TV-MA"),
        )
        assertEquals("R", pickCertificate("movie", "The Matrix", "1999", hits))
        assertEquals("TV-MA", pickCertificate("series", "Carrie", "2026", hits))
        assertEquals("TV-MA", pickCertificate("series", "Breaking Bad", "2008-01-20", hits))
        assertNull(pickCertificate("movie", "Carrie", "2026", hits))
        assertEquals("TV-MA", pickCertificate("series", "Carrie", null, hits))
    }

    @Test
    fun parsesJustWatchEdges() {
        val hits = parseJustWatch(
            """
            {"data":{"popularTitles":{"edges":[
              {"node":{"objectType":"SHOW","content":{"title":"Breaking Bad","ageCertification":"TV-MA","originalReleaseYear":2008}}},
              {"node":{"objectType":"MOVIE","content":{"title":"El Camino: A Breaking Bad Movie","ageCertification":"R","originalReleaseYear":2019}}},
              {"node":{"objectType":"MOVIE","content":{"title":"No Half Measures","ageCertification":"","originalReleaseYear":2013}}}
            ]}}}
            """.trimIndent(),
        )
        assertEquals("TV-MA", pickCertificate("series", "Breaking Bad", "2008", hits))
        assertEquals("R", pickCertificate("movie", "El Camino: A Breaking Bad Movie", "2019", hits))
        assertNull(pickCertificate("movie", "No Half Measures", "2013", hits))
    }
}
