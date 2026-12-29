package com.nawflix.friend

import com.nuvio.tv.core.party.PartyRepository
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.JsonObject

/** Only the viewing fields are kept in memory. Never import desktop credentials or change TV settings. */
internal data class HomeHistory(
    val watched: List<RemoteMovie> = emptyList(),
    val progress: List<RemoteMovie> = emptyList(),
    val refused: Set<String> = emptySet()
)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun linkedHistory(directory: File, party: PartyRepository, profile: Int): Flow<HomeHistory> {
    fun session(): Pair<String, String>? {
        val account = party.duoProfile()?.takeIf { it.substringAfterLast('|') == profile.toString() } ?: return null
        val file = File(directory, friendStore(account))
        val token = runCatching { FriendAccess.read(file.takeIf { it.isFile }?.readText())?.token }.getOrNull()
        return token?.let { account to it }
    }
    return flow {
        while (currentCoroutineContext().isActive) {
            FriendPresence.awaitForeground()
            emit(session())
            delay(2500)
        }
    }.distinctUntilChanged().flatMapLatest { credentials ->
        flow {
            emit(HomeHistory())
            if (credentials == null) return@flow
            val client = FriendClient(friendDomain, credentials.second, { session() == credentials }, party)
            var revision = ""
            while (currentCoroutineContext().isActive) {
                FriendPresence.awaitForeground()
                if (session() != credentials) break
                if (FriendPresence.foreground.value) {
                    var interval = 180000L
                    val next = try {
                        val info = client.call("f-vault-info")
                        val head = info["head"] as? JsonObject
                        val version = listOf(info.str("owner"),info.str("slot"),head?.str("version")).joinToString("|")
                        if (version == revision) null else {
                            val shelf = if (head != null) client.readShelf(info) else null
                            revision = version
                            if (shelf == null) HomeHistory() else HomeHistory(shelf.watched,shelf.progress,shelf.refused)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        interval = 60000L
                        if (e is FriendError && e.status in listOf(401,403)) {
                            revision = ""
                            HomeHistory()
                        } else null
                    }
                    if (next != null && session() == credentials) emit(next)
                    // The outer flow already watches the session. Wake only for resume or the next refresh.
                    withTimeoutOrNull(interval) { FriendPresence.foreground.first { !it } }
                }
            }
        }
    }.distinctUntilChanged()
}
