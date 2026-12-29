package com.nawflix.friend

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastLoungeTest {
    private val state = buildJsonObject { put("me", "x") }

    @Test
    fun `the last page is only given back to the same connection`() {
        LastLounge.keep("a", state)
        assertEquals(state, LastLounge.of("a"))
        assertNull(LastLounge.of("b"))
        assertNull(LastLounge.of(null))
        assertNull(LastLounge.of(""))
        LastLounge.keepFilms("a", listOf(state))
        assertEquals(listOf(state), LastLounge.filmsOf("a"))
        assertEquals(emptyList<Any>(), LastLounge.filmsOf("b"))
        LastLounge.clear()
        assertNull(LastLounge.of("a"))
        assertEquals(emptyList<Any>(), LastLounge.filmsOf("a"))
    }

    @Test
    fun `nothing is kept without a connection`() {
        LastLounge.keep("", state)
        assertNull(LastLounge.of(""))
    }
}
