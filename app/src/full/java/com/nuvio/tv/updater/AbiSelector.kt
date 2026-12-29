package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.dto.GitHubAssetDto

internal object AbiSelector {
    private fun version(tag: String): String? {
        val version = tag.removePrefix("v")
        // VersionUtils also accepts whitespace and an uppercase V. Neither belongs in a TV asset.
        return version.takeIf { it == VersionUtils.normalize(it) && VersionUtils.parse(it) != null }
    }

    fun fileName(tag: String): String? = version(tag)?.let { "Lounge-$it-Android-TV.apk" }

    fun chooseTvAsset(tag: String, assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val expected = fileName(tag) ?: return null
        return assets.firstOrNull { it.name == expected }
    }

    fun matchesArchive(tag: String, expectedPackage: String, packageName: String?, versionName: String?): Boolean =
        packageName == expectedPackage && versionName != null && versionName == version(tag)
}
