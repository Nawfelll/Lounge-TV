package com.nuvio.tv.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShadowCopyDataStoreTest {
    private val saved = emptyPreferences().toMutablePreferences().apply {
        this[booleanPreferencesKey("enabled")] = true
    }.toPreferences()

    @Test
    fun simultaneousSubscribersShareOneInitialBackup() = runTest {
        var reads = 0
        val delegate = mockk<DataStore<Preferences>>()
        every { delegate.data } returns flow {
            reads++
            emit(saved)
        }
        val factory = mockk<ProfileDataStoreFactory>(relaxed = true)
        val store = ShadowCopyDataStore(delegate, "layout_settings", this, factory)

        repeat(20) { assertEquals(saved, store.data.first()) }
        runCurrent()
        assertEquals(21, reads)
        assertEquals(saved, store.data.first())
        runCurrent()
        assertEquals(22, reads)
        verify(exactly = 1) { factory.writeShadowCopy("layout_settings", saved) }
    }

    @Test
    fun emptyFirstReadAllowsALaterBackup() = runTest {
        val values = MutableStateFlow(emptyPreferences())
        val delegate = mockk<DataStore<Preferences>>()
        every { delegate.data } returns values
        val factory = mockk<ProfileDataStoreFactory>(relaxed = true)
        val store = ShadowCopyDataStore(delegate, "layout_settings_p2", this, factory)

        store.data.first()
        runCurrent()
        verify(exactly = 0) { factory.writeShadowCopy(any(), any()) }
        values.value = saved
        store.data.first()
        runCurrent()
        verify(exactly = 1) { factory.writeShadowCopy("layout_settings_p2", saved) }
    }
}
