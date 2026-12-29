package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.components.FilmOpening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnownFilmTest {
    private fun film(id: String = "tt0076759", type: ContentType = ContentType.MOVIE, text: String? = "Un résumé") = MetaPreview(
        id = id, type = type, name = "La Guerre des étoiles", poster = null, posterShape = PosterShape.POSTER,
        background = "fond", logo = "logo", description = text, releaseInfo = "1977", imdbRating = 8.6f, genres = listOf("Aventure")
    )

    @Test
    fun `a title shows what the home knows of it`() {
        val page = film().asKnownPage()!!
        assertEquals("tt0076759", page.id)
        assertEquals("Un résumé", page.description)
        assertEquals("logo", page.logo)
        assertTrue(page.videos.isEmpty())
        assertTrue(page.playsAtOnce())
    }

    @Test
    fun `a series is shown but waits for its episodes`() {
        assertFalse(film(type = ContentType.SERIES).asKnownPage()!!.playsAtOnce())
    }

    @Test
    fun `a film without its final identifier is not played at once`() {
        assertFalse(film(id = "tmdb:11").asKnownPage()!!.playsAtOnce())
    }

    @Test
    fun `without text there is nothing to show`() {
        assertNull(film(text = null).asKnownPage())
        assertNull(film(text = " ").asKnownPage())
    }

    @Test
    fun `only the film that was opened is known`() {
        FilmOpening.know(film())
        assertEquals("tt0076759", FilmOpening.known("tt0076759")?.id)
        assertNull(FilmOpening.known("tt0080684"))
    }
}
