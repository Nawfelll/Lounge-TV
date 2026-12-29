package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

class CinemaHeroTest {
    private fun films(vararg ids: String): List<MetaPreview> =
        ids.map { regeCineClubSelection.first().copy(id = it, name = it, background = "image/$it") }

    private fun row(items: List<MetaPreview>) = CatalogRow(
        addonId = "test", addonName = "Test", addonBaseUrl = "", catalogId = "movies",
        catalogName = "Movies", type = ContentType.MOVIE, items = items
    )

    @Test fun startupUsesDisplayOrderAndOnlyEagerHomeCatalogs() {
        val order = listOf("collection", "lazy", "second", "first")
        val home = setOf("first", "second", "lazy")
        assertEquals("second", firstCinemaCatalog(order, home, setOf("lazy")))
        assertNull(firstCinemaCatalog(order, home, home))
    }

    @Test fun preloadAndBillboardUseTheSameFirstEligibleArtwork() {
        val visible = films("visible").single()
        val first = films("refused") + visible.copy(id = "blank", background = " ") + visible
        val rows = listOf(row(first), row(listOf(visible.copy(background = "different")) + films("next")))
        val recommendations = RecommendedHome(refusedIds = setOf("refused"))
        val preload = cinemaHeroCandidates(recommendations, rows.take(1), allowFallback = false)
        val displayed = cinemaHeroCandidates(recommendations, rows)
        assertSame(visible, preload.first())
        assertSame(preload.first(), displayed.first())
        assertEquals(listOf("visible", "next"), displayed.map { it.id })
    }

    @Test fun recommendationsTakePrecedenceAndEmptyStartupDoesNotWarmTheClub() {
        val recommended = RecommendedHome(hero = films("recommended"))
        val rows = listOf(row(films("catalog")))
        assertSame(recommended.hero, cinemaHeroCandidates(recommended, rows, allowFallback = false))
        assertSame(recommended.hero, cinemaHeroCandidates(recommended, rows))
        assertEquals(emptyList<MetaPreview>(), cinemaHeroCandidates(null, emptyList(), allowFallback = false))
        assertSame(regeCineClubSelection, cinemaHeroCandidates(null, emptyList()))
    }

    @Test fun rawStartupRowSkipsUnreleasedFilmsBeforeLimitingToOne() {
        val future = films("future").single().copy(releaseInfo = "2030")
        val released = films("released", "next").map { it.copy(releaseInfo = "2024") }
        val rows = listOf(row(listOf(future) + released))
        val preload = cinemaHeroCandidates(null, rows, false, releasedBy = LocalDate.of(2026, 1, 1), limit = 1)
        assertSame(released.first(), preload.single())
        assertSame(future, cinemaHeroCandidates(null, rows).first())
    }

    @Test fun firstRealTitlesReplaceTheEntireFallbackEvenAfterNavigation() {
        val fresh = films("a", "b")
        assertSame(fresh, stableCinemaHero(regeCineClubSelection, fresh, 2, emptySet()))
    }

    @Test fun firstCatalogThenReorderedCatalogThenRecommendationsKeepAllThreeVisibleTitles() {
        val first = films("Avengers", "next", "a", "b", "previous")
        val later = stableCinemaHero(first, films("c", "d", "e"), 0, emptySet())
        val result = stableCinemaHero(later, films("Star Wars", "next", "f"), 0, emptySet())

        assertEquals(films("Avengers", "next", "c", "d", "previous"), later)
        assertEquals(films("Avengers", "next", "Star Wars", "f", "previous"), result)
        assertSame(first.first(), result.first())
    }

    @Test fun navigationBeforeRefreshProtectsTheCurrentPositionAndBothHints() {
        val first = films("a", "b", "c", "d", "e")
        val fresh = films("x", "y", "z", "c", "a")
        assertEquals(films("x", "b", "c", "d", "y"), stableCinemaHero(first, fresh, 2, emptySet()))
        assertEquals(films("a", "x", "y", "d", "e"), stableCinemaHero(first, fresh, 4, emptySet()))
    }

    @Test fun shortListsAndRestoredIndexStayValidEvenWhenRecommendationsClear() {
        val fresh = films("x", "y", "z")
        for (size in 1..3) {
            val first = films("a", "b", "c").take(size)
            assertEquals(first, stableCinemaHero(first, fresh, 7, emptySet()))
            assertEquals(first, stableCinemaHero(first, emptyList(), 0, emptySet()))
        }
    }

    @Test fun artworkOfTheVisibleTitleStaysPutAndHiddenSlotsNeverDuplicateIt() {
        val first = films("a", "b", "c", "d", "e")
        val fresh = listOf(first.first().copy(background = "changed")) + films("d", "d")
        assertEquals(films("a", "b", "d", "c", "e"), stableCinemaHero(first, fresh, 0, emptySet()))
    }

    @Test fun refusalOverridesTheVisibleTitleAndDropsItFromTheOldPool() {
        val first = films("a", "b", "c", "d")
        assertEquals(films("x", "b", "c", "d"), stableCinemaHero(first, films("x"), 0, setOf("a")))
        assertEquals(films("b", "c"), stableCinemaHero(first, films("b", "c"), 0, setOf("a", "d")))
    }

    @Test fun allPreviousTitlesRefusedLeavesOnlyDistinctReplacements() {
        val first = films("a", "b", "c")
        val fresh = films("x", "y", "x")
        assertEquals(films("x", "y"), stableCinemaHero(first, fresh, 0, setOf("a", "b", "c")))
    }

    @Test fun aNewVisitStartsDirectlyWithItsOwnCandidates() {
        val fresh = films("Star Wars", "a", "b")
        assertSame(fresh, stableCinemaHero(emptyList(), fresh, 0, emptySet()))
    }
}
