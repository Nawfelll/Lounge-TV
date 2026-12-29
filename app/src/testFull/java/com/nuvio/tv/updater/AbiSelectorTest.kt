package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.dto.GitHubAssetDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbiSelectorTest {
    private val tv = GitHubAssetDto("Lounge-3.0.7-Android-TV.apk", "tv")
    private val phone = GitHubAssetDto("Lounge-3.0.7-Android-Telephone.apk", "phone")

    @Test
    fun acceptsOnlyTheMatchingTvAssetWithOrWithoutLowercaseV() {
        assertEquals(tv, AbiSelector.chooseTvAsset("3.0.7", listOf(tv)))
        assertEquals(tv, AbiSelector.chooseTvAsset("v3.0.7", listOf(phone, tv)))
        assertEquals(tv, AbiSelector.chooseTvAsset("3.0.7", listOf(tv, phone)))
        assertNull(AbiSelector.chooseTvAsset("3.0.7", listOf(phone)))
        assertNull(AbiSelector.chooseTvAsset("3.0.7", emptyList()))
        assertNull(AbiSelector.chooseTvAsset("3.0.8", listOf(tv)))
    }

    @Test
    fun rejectsLookalikesEvenWhenAlone() {
        for (name in listOf(
            "Lounge-3.0.7-Android-TV.exe",
            "Lounge-3.0.7-Android-TV.APK",
            "Lounge-3.0.7-Android-tv.apk",
            "Lounge-3.0.7-Android-TV-arm64-v8a.apk",
            "Lounge-v3.0.7-Android-TV.apk",
            "Lounge-3.0.7-Android-TV.apk "
        )) {
            assertNull(name, AbiSelector.chooseTvAsset("v3.0.7", listOf(tv.copy(name = name))))
        }
        for (tag in listOf("", "V3.0.7", "vv3.0.7", " 3.0.7", "3.0.7 ", "latest")) {
            assertNull(tag, AbiSelector.fileName(tag))
        }
    }

    @Test
    fun preservesTheWholeReleaseVersion() {
        assertEquals("Lounge-3.0.7-beta.1+42-Android-TV.apk", AbiSelector.fileName("v3.0.7-beta.1+42"))
        assertNull(AbiSelector.chooseTvAsset("v3.0.7-beta.1", listOf(tv)))
    }

    @Test
    fun checksBothArchiveFields() {
        assertTrue(AbiSelector.matchesArchive("v3.0.7", "tv", "tv", "3.0.7"))
        assertFalse(AbiSelector.matchesArchive("v3.0.7", "tv", "phone", "3.0.7"))
        assertFalse(AbiSelector.matchesArchive("v3.0.7", "tv", "tv", "3.0.8"))
        assertFalse(AbiSelector.matchesArchive("v3.0.7", "tv", "tv", null))
        assertFalse(AbiSelector.matchesArchive("latest", "tv", "tv", null))
    }
}
