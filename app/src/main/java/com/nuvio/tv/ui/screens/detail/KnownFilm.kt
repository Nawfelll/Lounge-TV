package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.theme.NuvioTheme

private val finalId = Regex("tt\\d+")

/** The page of a title from what the home already shows, while the whole page is on its way. */
internal fun MetaPreview.asKnownPage(): Meta? {
    if (name.isBlank() || description.isNullOrBlank()) return null
    return Meta(
        id = id, type = type, rawType = rawType, name = name, poster = poster, posterShape = posterShape,
        background = background, logo = logo, description = description, releaseInfo = releaseInfo, status = status,
        imdbRating = imdbRating, genres = genres, runtime = runtime, director = director, writer = writer,
        cast = emptyList(), videos = emptyList(), ageRating = ageRating, country = country, awards = null,
        language = language, links = links, trailerYtIds = trailerYtIds, imdbId = imdbId, slug = slug,
        released = released, landscapePoster = landscapePoster, rawPosterUrl = rawPosterUrl,
        behaviorHints = behaviorHints, trailers = trailers
    )
}

/**
 * Films only: a series cannot be played before its episodes are known. Only with the final
 * identifier, so playing at once keeps the same history as playing later.
 */
internal fun Meta.playsAtOnce(): Boolean = type == ContentType.MOVIE && finalId.matches(id)

/** The top of the page at the same place as the real one, without buttons yet. */
@Composable
internal fun KnownHero(title: Meta, showFullReleaseDate: Boolean) {
    var logoFailed by remember(title.logo) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().height(540.dp), verticalArrangement = Arrangement.Bottom) {
        Column(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, bottom = 40.dp)) {
            if (!title.logo.isNullOrBlank() && !logoFailed) AsyncImage(
                model = title.logo,
                contentDescription = title.name,
                onError = { logoFailed = true },
                modifier = Modifier.padding(bottom = NuvioTheme.spacing.lg).height(100.dp).fillMaxWidth(.4f),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart
            ) else Text(
                title.name,
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light),
                color = NuvioTheme.colors.TextPrimary,
                modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
            )
            MetaInfoRow(title, hideImdbRating = false, showFullReleaseDate = showFullReleaseDate)
            Spacer(Modifier.height(14.dp))
            Text(
                title.description.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(.54f)
            )
            // The room of the buttons, which come with the episodes.
            Spacer(Modifier.height(22.dp))
            Spacer(Modifier.height(48.dp).width(150.dp).background(Color.White.copy(alpha = .12f), RoundedCornerShape(14.dp)))
        }
    }
}
