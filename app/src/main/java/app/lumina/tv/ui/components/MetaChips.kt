package app.lumina.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.data.Title
import app.lumina.tv.data.mpaToken
import app.lumina.tv.ui.releaseLabel
import app.lumina.tv.ui.theme.ChipGlass
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.ImdbGold
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.Space

private val PillShape = RoundedCornerShape(6.dp)

/**
 * Clean metadata strip: IMDb rating badge, certificate pill, year, runtime, and genres.
 */
@Composable
fun MetaChips(title: Title, modifier: Modifier = Modifier) {
    val year = title.year?.takeIf { it.isNotBlank() } ?: title.releaseInfo?.takeIf { it.isNotBlank() }
    val movieDate = if (title.type == "movie") releaseLabel(title.released)?.takeIf { it != year } else null
    val rating = title.imdbRating?.takeIf { it.isNotBlank() && it != "null" }
    val certificate = mpaToken(title.contentRating)
    val runtime = title.runtime?.takeIf { it.isNotBlank() }
    if (year == null && movieDate == null && rating == null && certificate == null && runtime == null && title.genres.isEmpty()) return
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rating != null) {
            Text(
                "IMDb $rating",
                color = OnAmber,
                style = LuminaType.Caption.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier
                    .background(ImdbGold, PillShape)
                    .padding(horizontal = Space.Xs, vertical = 2.dp),
            )
        }
        if (certificate != null) {
            Text(
                certificate,
                color = Mist,
                style = LuminaType.Caption.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                modifier = Modifier
                    .background(ChipGlass, PillShape)
                    .border(1.dp, Hairline, PillShape)
                    .padding(horizontal = Space.Xs, vertical = 2.dp),
            )
        }
        val facts = buildList {
            if (year != null) add(year)
            if (movieDate != null) add(movieDate)
            if (runtime != null) add(runtime)
        }
        if (facts.isNotEmpty()) {
            MetaText(facts.joinToString("  ·  "))
        }
        if (title.genres.isNotEmpty()) {
            Text(
                title.genres.take(3).joinToString("  ·  "),
                color = MistDim,
                style = LuminaType.BodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetaText(text: String) {
    Text(
        text,
        color = Mist.copy(alpha = 0.94f),
        style = LuminaType.BodySmall.copy(fontWeight = FontWeight.Medium),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
