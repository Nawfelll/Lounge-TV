package com.nawflix.friend

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import kotlin.time.TimeSource

internal val cloudStatus=MutableStateFlow("")
internal var listPage=MutableStateFlow(false)

internal data class ListCopy(val raw:String, val marker:String?)
private fun JsonObject.items()=rows("items")
private fun JsonObject.itemKey()=str("type").lowercase()+":"+str("id")

// Merge changes relative to the last snapshot acknowledged on this device.
// A deletion wins over an unchanged value. Concurrent edits retain the changed object.
internal fun mergeLists(base:JsonArray,local:JsonArray,remote:JsonArray):JsonArray{
    fun combine(b:JsonObject?,l:JsonObject,r:JsonObject):JsonObject{
        return JsonObject((l.keys+r.keys).associateWith{k->
            if(l[k]==b?.get(k))r[k]?:JsonNull else l[k]?:JsonNull
        })
    }
    fun merge(old:List<JsonObject>,left:List<JsonObject>,right:List<JsonObject>,items:Boolean):List<JsonObject>{
        fun index(list:List<JsonObject>)=list.associateBy{if(items)it.itemKey() else it.str("id")}
        val before=index(old)
        val a=index(left)
        val b=index(right)
        // The order comes from the screen that changed it. When both did, a move made here wins.
        val first=before.keys.toList()
        val untouched=a.keys.toList()==first
        val moved=a.keys.filter{it in before}!=first.filter{it in a}
        val order=if(untouched || b.keys.toList()!=first && !moved)b.keys+a.keys else a.keys+b.keys
        return order.mapNotNull{key->
            val original=before[key]
            val l=a[key]
            val r=b[key]
            when{
                l==original -> r
                r==original || l==r -> l
                l==null -> r
                r==null -> l
                items -> combine(original,l,r)
                else -> JsonObject(combine(original,l,r)+("items" to JsonArray(
                    merge(original?.items().orEmpty(),l.items(),r.items(),true))))
            }
        }
    }
    val merged=merge(base.map{it.jsonObject},local.map{it.jsonObject},remote.map{it.jsonObject},false)
    val names=merged.associate{it.str("id") to it.str("name")}
    // Two offline devices could independently introduce a circular playlist link.
    val links=mutableMapOf<String,MutableSet<String>>()
    fun reaches(start:String,target:String):Boolean{
        val queue=ArrayDeque<String>()
        val seen=mutableSetOf<String>()
        queue.add(start)
        while(queue.isNotEmpty()){
            val id=queue.removeFirst()
            if(id==target)return true
            if(seen.add(id))queue.addAll(links[id].orEmpty())
        }
        return false
    }
    return JsonArray(merged.map{list->
        val from=list.str("id")
        JsonObject(list+("items" to JsonArray(list.items().mapNotNull{item->
            if(item.str("type")!="playlist")item else {
                val to=item.str("id")
                if(to !in names || reaches(to,from))null else{
                    links.getOrPut(from){mutableSetOf()}.add(to)
                    JsonObject(item+("name" to JsonPrimitive(names.getValue(to))))
                }
            }
        })))
    })
}

private fun JsonObject.isOrdered()=this["ordered"]==JsonPrimitive(true)

private fun canonicalLists(raw:String)=canonicalLists(Json.parseToJsonElement(raw).jsonArray)
private fun canonicalLists(lists:JsonArray)=JsonArray(lists.map{value->
    val list=value.jsonObject
    buildJsonObject{
        put("id",list.getValue("id"));put("name",list.getValue("name"))
        put("discovery",list["discovery"]?:JsonPrimitive(false))
        // Only written when true: versions up to 3.0.8 do not know it.
        if(list.isOrdered())put("ordered",true)
        put("items",JsonArray(list["items"]?.jsonArray.orEmpty().map{entry->
            val row=entry.jsonObject
            buildJsonObject{
                for(k in listOf("id","name","type"))put(k,row.getValue(k))
                for(k in listOf("poster","background","logo","addonBaseUrl"))put(k,row[k]?:JsonNull)
                put("hiddenSeasons",row["hiddenSeasons"]?:JsonArray(emptyList()))
            }
        }))
    }
})

internal suspend fun mirrorLists(snapshot:ListCopy,call:suspend (String,JsonObjectBuilder.()->Unit)->JsonObject):ListCopy{
    val local=canonicalLists(snapshot.raw)
    val last=snapshot.marker?.let{Json.parseToJsonElement(it).jsonObject}
    val owner=last?.str("owner").orEmpty()
    val base=last?.str("revision")?.toLongOrNull()?:0L
    val known=canonicalLists(last?.get("lists")?.jsonArray?:JsonArray(emptyList()))
    val response=call("f-lists"){put("owner",owner);put("base",base)}
    val identity=response.str("owner").also{require(it.length==64)}
    var revision=response.str("revision").toLong()
    val served=response["lists"]?.jsonArray?.let(::canonicalLists)?:known.also{check(owner==identity && base==revision)}
    // An older version drops the mark of a saga when it saves: it is put back here, without answering it.
    val sagas=if(owner.isNotBlank() && owner!=identity)emptySet() else (known+local).map{it.jsonObject}.filter{it.isOrdered()}.map{it.str("id")}.toSet()
    val remote=canonicalLists(JsonArray(served.map{list->
        if(list.jsonObject.str("id") in sagas)JsonObject(list.jsonObject+("ordered" to JsonPrimitive(true))) else list
    }))
    // Never push a previous account's lists into a newly linked account.
    val combined=when{
        owner.isNotBlank() && owner!=identity-> remote
        // A restored archive predates the first cloud revision. Seed it once,
        // but never resurrect lists deleted on another device after that.
        last?.flag("restore")==true && revision==0L -> local
        else -> mergeLists(known,local,remote)
    }
    if(combined!=remote || revision==0L && local.isNotEmpty() && owner==identity){
        val saved=call("f-lists-save"){put("owner",identity);put("base",revision);put("lists",combined)}
        check(saved.str("owner")==identity && saved.str("revision").toLong()==revision+1)
        revision++
    }
    val marker=buildJsonObject{put("owner",identity);put("revision",revision);put("lists",combined)}
    return ListCopy(if(local==combined)snapshot.raw else combined.toString(),marker.toString())
}
internal fun restoredMarker(raw:String)=buildJsonObject{
    put("restore",true);put("lists",canonicalLists(raw))
}.toString()

internal suspend fun syncPlaylists(
    profile:()->String?, token:(String)->String?, client:(String,()->Boolean)->FriendClient,
    read:suspend (String,()->Boolean)->ListCopy,
    commit:suspend (String,ListCopy,ListCopy,()->Boolean)->Boolean
){
    var saved:ListCopy?=null
    var credential:String?=null
    var last=TimeSource.Monotonic.markNow()
    var retry=0L
    var visible=false
    try{
        while(currentCoroutineContext().isActive){
            try{
                if(!FriendPresence.foreground.value){
                    visible=false
                    FriendPresence.awaitForeground()
                }
                val account=profile()
                val access=account?.let(token)
                if(credential!=access){saved=null;credential=access;retry=0;cloudStatus.value=""}
                if(account==null || access==null || !FriendPresence.foreground.value){visible=false;delay(1500);continue}
                fun valid()=profile()==account && token(account)==access
                val local=read(account,::valid)
                val page=listPage.value
                if(local!=saved || !visible && page || last.elapsedNow().inWholeSeconds >= (if(page)12 else 50)){
                    cloudStatus.value=if(saved!=null && saved!=local)"Enregistrement…" else "Synchronisation…"
                    val transport=client(access,::valid)
                    val next=mirrorLists(local){action,body->transport.call(action,body)}
                    if(!valid() || (local!=next && !commit(account,local,next,::valid))){delay(350);continue}
                    saved=next
                    last=TimeSource.Monotonic.markNow()
                    retry=0L
                    cloudStatus.value="Playlists synchronisées"
                }
                visible=page
                delay(1600)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                saved=null
                val code=(e as? FriendError)?.status
                cloudStatus.value=when(code){
                    401,403->"Reconnecte ton profil Lounge"
                    413->"Playlists trop volumineuses · copie locale conservée"
                    409->"Synchronisation…"
                    else->"Sur cet appareil · nouvelle tentative automatique"
                }
                retry=if(code==409)900 else if(code==429)60000 else (retry*2).coerceIn(3000,60000)
                delay(retry)
            }
        }
    }finally{cloudStatus.value=""}
}
