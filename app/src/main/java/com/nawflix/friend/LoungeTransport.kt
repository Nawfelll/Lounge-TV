package com.nawflix.friend

import com.nuvio.tv.core.party.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

// Only a Lounge device session is sent. Never forward a source, extension or file path.
private val roomsHttp by lazy {
    OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(9,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS)
        .pingInterval(25,TimeUnit.SECONDS).build()
}
private val mediaFields=setOf("type","meta_id","meta_type","video_id","season","episode","title","episode_title")
private val paramsAllowed=setOf("p_media","p_code","p_party_id","p_member_id","p_playback","p_host_only","p_after","p_body","p_client_id")
private fun filterRoomParams(params:JsonObject)=buildJsonObject{
    for((field,value) in params)if(field in paramsAllowed){
        if(field=="p_media")put(field,JsonObject(value.jsonObject.filter{(key,v)->
            key in mediaFields && (v !is JsonPrimitive || !v.isString || (!v.content.contains("://") && !v.content.contains('\\') && !v.content.startsWith("/") && !v.content.startsWith("magnet:",true)))
        })) else put(field,value)
    }
}

internal suspend fun monitorLoungeSession(identity:()->String?,load:(String)->String?){
    var current:String?=null
    try {
        while(currentCoroutineContext().isActive){
            // An existing transport must still notice revocation during a session.
            if(current==null)FriendPresence.awaitForeground()
            val account=identity()
            fun readToken()=if(account!=null && identity()==account)runCatching{FriendAccess.read(load(friendStore(account)))?.token}.getOrNull() else null
            val token=readToken()
            if(current!=token){
                current=token
                Together.set(token?.let{LoungeTransport(it){readToken()==it}})
            }
            delay(1000)
        }
    }finally{if((Together.network.value as? LoungeTransport)?.uses(current)==true)Together.set(null)}
}

private class LoungeTransport(private val token:String,private val valid:()->Boolean):LoungeNetwork{
    fun uses(value:String?)=token==value
    private fun req(path:String)=Request.Builder().url("https://nawflix-duo."+friendDomain+".workers.dev/together/"+path)
        .header("Authorization","Bearer "+token)
    override suspend fun post(action:String,params:JsonObject)=withContext(Dispatchers.IO){
        check(valid())
        val body=filterRoomParams(params).toString().toRequestBody("application/json".toMediaType())
        roomsHttp.newCall(req(action).post(body).build()).execute().use{response->
            if(!response.isSuccessful)throw IOException("Lounge Together HTTP "+response.code)
            val text=response.body?.string() ?: throw IOException("Réponse vide")
            check(valid() && text.length<=262144)
            text
        }
    }
    override fun open(scope:CoroutineScope,room:String,onMessage:(String,JsonObject)->Unit,onConnected:(Boolean)->Unit):RoomConnection{
        require(room.matches(Regex("[A-HJ-NP-Z2-9]{6}")))
        return object:RoomConnection{
            @Volatile private var ws:WebSocket?=null
            private val job=scope.launch(Dispatchers.IO){
                var retry=900L
                while(isActive && valid()){
                    val done=CompletableDeferred<Boolean>()
                    val listener=object:WebSocketListener(){
                        override fun onOpen(socket:WebSocket,response:Response){
                            if(!scope.isActive || !valid()){socket.cancel();done.complete(true);return}
                            ws=socket
                            retry=900L
                            onConnected(true)
                        }
                        override fun onMessage(socket:WebSocket,text:String){
                            if(!scope.isActive || ws!==socket || text.length>131072)return
                            val obj=runCatching{Json.parseToJsonElement(text).jsonObject}.getOrNull()?:return
                            onMessage(obj.str("event"),obj["payload"] as? JsonObject ?:return)
                        }
                        override fun onClosing(socket:WebSocket,code:Int,reason:String){socket.close(1000,null);done.complete(code==4001)}
                        override fun onClosed(socket:WebSocket,code:Int,reason:String){done.complete(code==4001)}
                        override fun onFailure(socket:WebSocket,t:Throwable,response:Response?){done.complete(response?.code in listOf(401,403,404,410))}
                    }
                    val socket=roomsHttp.newWebSocket(req("live/"+room).build(),listener)
                    val expired=try{done.await()}finally{ws=null;socket.cancel()}
                    onConnected(false)
                    if(expired){onMessage("ended",buildJsonObject{});break}
                    delay(retry)
                    retry=minOf(12000L,retry*2)
                }
            }
            override fun emit(event:String,payload:JsonObject){
                if(event in setOf("state","state_request","status"))ws?.send(buildJsonObject{put("event",event);put("payload",payload)}.toString())
            }
            override fun close(){ws?.close(1000,"leave");job.cancel()}
        }
    }
}

