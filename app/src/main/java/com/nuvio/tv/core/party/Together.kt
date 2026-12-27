package com.nuvio.tv.core.party

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*

internal interface RoomConnection {
    fun emit(event:String, payload:JsonObject)
    fun close()
}
internal interface LoungeNetwork {
    suspend fun post(action:String,params:JsonObject):String
    fun open(scope:CoroutineScope,room:String,onMessage:(String,JsonObject)->Unit,onConnected:(Boolean)->Unit):RoomConnection
}

internal object Together {
    val network=MutableStateFlow<LoungeNetwork?>(null)
    val signedIn=MutableStateFlow(false)
    fun set(next:LoungeNetwork?) {
        network.value=next
        signedIn.value=next!=null
    }
    suspend fun request(function:String,params:JsonObject=buildJsonObject{}):String =
        checkNotNull(network.value){"Connexion Lounge requise"}.post(function.removePrefix("watch_party_"),params)
}
internal class TogetherChannel(private val room:String){
    private var connection:RoomConnection?=null
    fun open(scope:CoroutineScope,onMessage:(String,JsonObject)->Unit,onConnected:(Boolean)->Unit) {
        connection=Together.network.value?.open(scope,room,onMessage,onConnected)
    }
    fun send(event:String,payload:JsonObject){connection?.emit(event,payload)}
    fun close(){connection?.close();connection=null}
}

