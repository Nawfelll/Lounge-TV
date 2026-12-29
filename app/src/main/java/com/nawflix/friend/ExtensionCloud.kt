package com.nawflix.friend

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import kotlin.time.TimeSource
import java.net.URI
import java.security.MessageDigest

internal data class ExtensionCopy(val urls: Map<String,Boolean>, val marker:String?)
private fun extensionKey(value:String):String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

// Android stores the base URL, Windows stores the manifest. Preserve case and private query parameters.
internal fun manifestAddress(raw:String):String? = runCatching {
    val value=raw.trim().substringBefore('#').replaceFirst(Regex("^stremio://",RegexOption.IGNORE_CASE),"https://")
    val uri=URI(value)
    require(uri.scheme.equals("https",true) || uri.scheme.equals("http",true))
    require(!uri.host.isNullOrEmpty() && uri.userInfo==null)
    val scheme=uri.scheme.lowercase()
    val port=uri.port.takeUnless{it<0 || it==443&&scheme=="https" || it==80&&scheme=="http"}
    val path=uri.rawPath.orEmpty().trimEnd('/')
    val suffix=if(path.endsWith(".json"))"" else "/manifest.json"
    scheme+"://"+uri.host.lowercase()+(port?.let{":"+it}?:"")+path+suffix+(uri.rawQuery?.let{"?"+it}?:"")
}.getOrNull()

internal suspend fun mirrorExtensions(snapshot:ExtensionCopy,call:suspend (String,JsonObjectBuilder.()->Unit)->JsonObject):ExtensionCopy{
    val last=snapshot.marker?.let{Json.parseToJsonElement(it).jsonObject}
    val owner=last?.str("owner").orEmpty()
    val known=last?.get("known") as? JsonObject
    val current=linkedMapOf<String,Boolean>()
    val localOnly=linkedMapOf<String,Boolean>()
    snapshot.urls.forEach{(url,enabled)->
        val k=manifestAddress(url)
        if(k==null)localOnly[url]=enabled else current[k]=enabled
    }
    val version=last?.str("revision")?.toLongOrNull()?:-1L
    val clean=known!=null && known.size==current.size && current.all{(url,enabled)->known.str(extensionKey(url))==enabled.toString()}
    val result=call("f-addons"){put("owner",owner);put("base",if(clean)version else -1L)}
    val identity=result.str("owner").also{require(it.length==64)}
    val rev=result.str("revision").toLong()
    if("addons" !in result){
        check(clean && owner==identity && rev==version)
        return snapshot
    }
    val rows=result.rows("addons").associateBy{it.str("url")}
    val changes=buildJsonArray{
        fun change(url:String,enabled:Boolean,removed:Boolean=false){
            add(buildJsonObject{put("url",url);put("enabled",enabled);put("removed",removed)})
        }
        // Never seed another account with credentials left by the preceding profile.
        if(owner.isBlank() || owner==identity){
            current.forEach{(url,enabled)->
                val before=known?.str(extensionKey(url)).orEmpty()
                val old=rows[url]
                val edited=before!=enabled.toString() && (known!=null || old==null)
                if(edited && (old==null || old.flag("removed") || old.flag("enabled")!=enabled))change(url,enabled)
            }
            if(known!=null)rows.forEach{(url,r)->
                if(!r.flag("removed") && url !in current && extensionKey(url) in known)change(url,false,true)
            }
        }
    }
    val saved=if(changes.isEmpty())result else call("f-addons-save"){
        put("owner",identity);put("base",rev);put("changes",changes)
    }.also{check(it.str("owner")==identity && it.str("revision").toLong()>rev && "addons" in it)}
    val merged=linkedMapOf<String,Boolean>()
    saved.rows("addons").filterNot{it.flag("removed")}.forEach{
        val url=it.str("url")
        check(manifestAddress(url)==url)
        merged[url]=it.flag("enabled")
    }
    // Preserve native ordering and spelling where possible, including TV base URLs.
    val next=linkedMapOf<String,Boolean>()
    val marker=buildJsonObject{
        put("owner",identity);put("revision",saved.getValue("revision"))
        put("known",buildJsonObject{merged.forEach{(url,on)->put(extensionKey(url),on)}})
    }
    for(url in snapshot.urls.keys){
        val k=manifestAddress(url)?:continue
        merged.remove(k)?.let{next[url]=it}
    }
    next.putAll(merged);next.putAll(localOnly)
    return ExtensionCopy(next,marker.toString())
}

internal suspend fun syncExtensions(
    profile:()->String?, token:(String)->String?, client:(String,()->Boolean)->FriendClient,
    read:suspend (()->Boolean)->ExtensionCopy?,
    commit:suspend (ExtensionCopy,ExtensionCopy,()->Boolean)->Boolean
){
    var saved:ExtensionCopy?=null
    var access:String?=null
    var last=TimeSource.Monotonic.markNow()
    var retry=0L
    while(currentCoroutineContext().isActive){
        try{
            if(!FriendPresence.foreground.value){
                saved=null
                FriendPresence.awaitForeground()
            }
            val account=profile()
            val key=account?.let(token)
            if(account==null || key==null || !FriendPresence.foreground.value){
                saved=null;delay(2000);continue
            }
            fun valid()=profile()==account && token(account)==key
            val previous=read(::valid)
            if(previous!=null && (previous!=saved || key!=access || last.elapsedNow().inWholeSeconds>=24)){
                val transport=client(key,::valid)
                val next=mirrorExtensions(previous){action,body->transport.call(action,body)}
                if(!valid() || (previous!=next && !commit(previous,next,::valid))){delay(600);continue}
                saved=next;access=key;last=TimeSource.Monotonic.markNow();retry=0L
            }
            delay(2400)
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            saved=null
            retry=when((e as? FriendError)?.status){409->1200L;429->60000L;else->(retry*2).coerceIn(4000L,60000L)}
            delay(retry)
        }
    }
}

