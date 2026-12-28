package com.nuvio.tv.data.local

import com.nawflix.friend.ShelfChange
import com.nawflix.friend.ShelfCopy
import com.nawflix.friend.ShelfStore
import com.nawflix.friend.positionKey
import com.nawflix.friend.shelfKey
import javax.inject.Inject
import javax.inject.Singleton

/** This profile's library, positions and watched titles, for the copy shared with the PC. */
@Singleton
class LoungeShelfStore @Inject constructor(
    private val library: LibraryPreferences,
    private val progress: WatchProgressPreferences,
    private val watched: WatchedItemsPreferences
) {
    internal val shelf = object : ShelfStore {
        override suspend fun read(profile: Int) = ShelfCopy(
            library.getAllItems(profile).associateBy { shelfKey(it.type, it.id) },
            progress.getAllRawEntries(profile),
            watched.getAllItems(profile).associateBy { positionKey(it.contentId, it.season, it.episode) }
        )

        override suspend fun apply(profile: Int, change: ShelfChange) {
            if (change.add.saved.isNotEmpty() || change.drop.saved.isNotEmpty()) {
                library.applyShared(profile, change.add.saved.values, change.drop.saved.values)
            }
            // Playback may have saved a newer position since the snapshot.
            progress.applyRemoteChanges(
                change.add.positions, change.drop.positions.keys, lastSuccessfulPushMs = 0L,
                profileId = profile, expectedDeletes = change.drop.positions
            )
            watched.applyRemoteChanges(
                change.add.seen.values.toList(),
                change.drop.seen.values.map { Triple(it.contentId, it.season, it.episode) },
                profileId = profile
            )
        }
    }
}
