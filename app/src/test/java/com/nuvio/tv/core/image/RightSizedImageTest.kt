package com.nuvio.tv.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class RightSizedImageTest {
    private val medium = "https://images.metahub.space/background/medium/tt0080684/img"
    private fun tmdb(size: String, file: String = "abc.jpg") = "https://image.tmdb.org/t/p/$size/$file"

    @Test
    fun `a home tile gets the small backdrop`() {
        assertEquals("https://images.metahub.space/background/small/tt0080684/img", rightSizedImageUrl(medium, 372, 210))
        assertEquals("https://live.metahub.space/background/small/tt1/img", rightSizedImageUrl("https://live.metahub.space/background/large/tt1/img", 372, 210))
    }

    @Test
    fun `a full screen picture or a 4K tile keeps its quality`() {
        assertEquals(medium, rightSizedImageUrl(medium, 1280, 720))
        assertEquals(medium, rightSizedImageUrl(medium, 744, 420))
        assertEquals(tmdb("w1280"), rightSizedImageUrl(tmdb("w1280"), 1920, 1080))
    }

    @Test
    fun `a backdrop cropped in an upright place still covers its height`() {
        assertEquals(medium, rightSizedImageUrl(medium, 250, 375))
        assertEquals(tmdb("w780"), rightSizedImageUrl(tmdb("w1280"), 250, 375))
    }

    @Test
    fun `posters use the first width that is large enough`() {
        assertEquals("https://images.metahub.space/poster/small/tt1/img", rightSizedImageUrl("https://images.metahub.space/poster/medium/tt1/img", 240, 360))
        assertEquals(tmdb("w300"), rightSizedImageUrl(tmdb("w500"), 252, 378))
        assertEquals(tmdb("w342"), rightSizedImageUrl(tmdb("w500"), 320, 480))
        assertEquals(tmdb("w500"), rightSizedImageUrl(tmdb("w500"), 400, 600))
        assertEquals(tmdb("w500"), rightSizedImageUrl(tmdb("original"), 372, 210))
    }

    @Test
    fun `a full HD screen does not decode the 4K original`() {
        val fullHd = tmdb("w1920_and_h1080_bestv2")
        assertEquals(fullHd, rightSizedImageUrl(tmdb("original"), 1920, 1080))
        assertEquals(fullHd, rightSizedImageUrl(fullHd, 1920, 1080))
        assertEquals(tmdb("w1280"), rightSizedImageUrl(tmdb("original"), 1280, 720))
        assertEquals(tmdb("original"), rightSizedImageUrl(tmdb("original"), 3840, 2160))
        assertEquals(tmdb("original"), rightSizedImageUrl(tmdb("original"), 1920, 800))
    }

    @Test
    fun `never a larger picture and nothing else is touched`() {
        assertEquals(tmdb("w185"), rightSizedImageUrl(tmdb("w185"), 372, 210))
        assertEquals(tmdb("w500", "logo.svg"), rightSizedImageUrl(tmdb("w500", "logo.svg"), 100, 50))
        val other = "https://example.com/background/medium/tt1/img?key=1"
        assertEquals(other, rightSizedImageUrl(other, 100, 50))
        assertEquals(medium, rightSizedImageUrl(medium, 0, 0))
    }
}
