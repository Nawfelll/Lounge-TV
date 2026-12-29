package com.nuvio.tv.ui.screens.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeStartupDebounceTest {
    @Test
    fun onlyVisibleProgressBlocksInitialFocus() {
        assertFalse(isHomeProgressReady(continueWatchingEnabled = true, initialCwResolved = false))
        assertTrue(isHomeProgressReady(continueWatchingEnabled = true, initialCwResolved = true))
        assertTrue(isHomeProgressReady(continueWatchingEnabled = false, initialCwResolved = false))
        assertTrue(isHomeProgressReady(continueWatchingEnabled = false, initialCwResolved = true))
    }

    @Test
    fun firstLayoutIsImmediateForEachCollectorAndLaterEditsAreBatched() = runTest {
        val prefs = MutableStateFlow(1)
        val layouts = prefs.debounceExceptFirstReady { 300L }
        val seen = mutableListOf<Int>()
        backgroundScope.launch { layouts.collect { seen.add(it) } }
        runCurrent()
        assertEquals(listOf(1), seen)

        prefs.value = 2
        advanceTimeBy(100)
        prefs.value = 3
        advanceTimeBy(299)
        assertEquals(listOf(1), seen)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(1, 3), seen)

        val second = mutableListOf<Int>()
        backgroundScope.launch { layouts.collect { second.add(it) } }
        runCurrent()
        assertEquals(listOf(3), second)
    }

    @Test
    fun emptyRowsDoNotDelayTheFirstPostersOrDisableLaterDebouncing() = runTest {
        val rows = MutableSharedFlow<Int>()
        val seen = mutableListOf<Int>()
        var loading = true
        backgroundScope.launch {
            rows.debounceExceptFirstReady(isReady = { it > 0 }) {
                if (loading) 300L else 80L
            }.collect { seen.add(it) }
        }
        runCurrent()
        rows.emit(0)
        advanceTimeBy(40)
        rows.emit(1)
        runCurrent()
        assertEquals(listOf(1), seen)

        rows.emit(2)
        advanceTimeBy(100)
        loading = false
        rows.emit(3)
        advanceTimeBy(79)
        assertEquals(listOf(1), seen)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(1, 3), seen)
    }
}
