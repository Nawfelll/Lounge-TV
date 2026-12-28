package com.nuvio.tv.ui.screens.party

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.core.party.PartyMedia
import com.nuvio.tv.core.party.PartyRepository
import java.io.File
import kotlinx.coroutines.launch

@Composable
internal fun FriendsActivity(vm: PartyViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val context = LocalContext.current.applicationContext
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    com.nawflix.friend.HistoryHost(vm.party,vm.party::duoProfile) { name ->
        File(context.noBackupFilesDir,name).takeIf { it.isFile }?.readText()
    }
    val shelf=androidx.hilt.navigation.compose.hiltViewModel<FriendArtViewModel>()
    androidx.compose.runtime.LaunchedEffect(vm,shelf){
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            fun token(account:String):String?{
                val file=File(context.noBackupFilesDir,com.nawflix.friend.friendStore(account))
                return com.nawflix.friend.FriendAccess.read(file.takeIf{it.isFile}?.readText())?.token
            }
            launch {
                com.nawflix.friend.syncExtensions(vm.party::duoProfile,::token,
                    {key,valid->com.nawflix.friend.FriendClient(com.nawflix.friend.friendDomain,key,valid,vm.party)},
                    shelf.addons::cloudSnapshot,shelf.addons::commitCloud)
            }
            launch {
                com.nawflix.friend.syncLibrary(context.noBackupFilesDir,vm.party::duoProfile,::token,
                    {key,valid->com.nawflix.friend.FriendClient(com.nawflix.friend.friendDomain,key,valid,vm.party)},
                    shelf.library.shelf)
            }
            com.nawflix.friend.syncPlaylists(vm.party::duoProfile,::token,
                {key,valid->com.nawflix.friend.FriendClient(com.nawflix.friend.friendDomain,key,valid,vm.party)},
                {_,valid->shelf.playlists.snapshot(valid)},
                {_,before,after,valid->shelf.playlists.commitMirror(before,after,valid)})
        }
    }
    val presence = com.nawflix.friend.FriendPresence
    androidx.compose.runtime.DisposableEffect(vm,owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _,_ ->
            presence.foreground.value = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        presence.foreground.value = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        owner.lifecycle.addObserver(observer)
        presence.start(vm.party,vm.party::duoProfile) { name ->
            File(context.noBackupFilesDir,name).takeIf { it.isFile }?.readText()
        }
        onDispose {
            owner.lifecycle.removeObserver(observer)
            presence.stop()
        }
    }
}

@dagger.hilt.android.lifecycle.HiltViewModel
class FriendArtViewModel @javax.inject.Inject constructor(
    val playlists:com.nuvio.tv.data.local.PlaylistStore,
    val addons:com.nuvio.tv.data.local.AddonPreferences,
    val library:com.nuvio.tv.data.local.LoungeShelfStore,
    repository: com.nuvio.tv.domain.repository.LibraryRepository
) : androidx.lifecycle.ViewModel() {
    val items = repository.libraryItems
}

@Composable
internal fun FriendDestination(watch:(String)->Unit,settings:()->Unit,details:(String,String)->Unit,
    privacy:Boolean=false,
    vm: PartyViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val context = LocalContext.current.applicationContext
    val folder = remember(context) { context.noBackupFilesDir }
    val source:FriendArtViewModel=androidx.hilt.navigation.compose.hiltViewModel()
    val items by source.items.collectAsState(initial=emptyList())
    val art=remember(items){
        com.nawflix.friend.libraryArt(items.asSequence().map{it.name to (it.imdbId ?: it.id)})
    }
    androidx.compose.runtime.CompositionLocalProvider(com.nawflix.friend.LocalArtIds provides art,
        com.nawflix.friend.LocalPcSource provides source,com.nawflix.friend.LocalPcDetails provides details){
        com.nawflix.friend.FriendPage(vm.party,vm.party::duoProfile,
        { name -> runCatching { File(folder,name).takeIf { it.isFile }?.readText() }.getOrNull() },
        { name,value -> File(folder,name).writeText(value) },
        watch,settings,true,vm.party::friendProfileName,privacy)
    }
}
