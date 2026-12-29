package com.nuvio.tv.updater

import com.nuvio.tv.core.player.ExternalPlaybackTracker

internal fun blocksUpdates(route: String?, external: Boolean): Boolean =
    external || route?.startsWith("player/") == true

// The idle job and install receiver live in the same process as the player.
// Keep only the application singleton, never the activity or its NavController.
internal object UpdatePlayback {
    @Volatile
    var route: String? = null

    @Volatile
    var tracker: ExternalPlaybackTracker? = null

    val active: Boolean
        get() = blocksUpdates(route, tracker?.isTracking == true || tracker?.autoNextOverlay?.value != null)
}
