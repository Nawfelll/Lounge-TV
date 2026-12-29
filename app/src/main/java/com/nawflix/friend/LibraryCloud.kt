package com.nawflix.friend

import com.nuvio.tv.data.mediaserver.ServerItemRef
import com.nuvio.tv.domain.model.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

// One library for the PC and the TV. The PC archive is the shared copy: the TV reads it,
// and sends its own additions, positions and removals for the PC to apply.

/** Library titles, positions and watched titles of one profile, by key. */
internal class ShelfCopy(
    val saved:Map<String,SavedLibraryItem> = emptyMap(),
    val positions:Map<String,WatchProgress> = emptyMap(),
    val seen:Map<String,WatchedItem> = emptyMap()
)
internal class ShelfChange(val add:ShelfCopy,val drop:ShelfCopy) {
    val isEmpty get()=listOf(add,drop).all{it.saved.isEmpty() && it.positions.isEmpty() && it.seen.isEmpty()}
}
internal interface ShelfStore {
    suspend fun read(profile:Int):ShelfCopy
    suspend fun apply(profile:Int,change:ShelfChange)
}

internal data class SyncPlan(val take:Set<String>,val drop:Set<String>,val send:Set<String>,val erase:Set<String>,val sent:Map<String,Long>)

/**
 * [base] is the archive as last seen, [remote] the archive now, [local] this TV.
 * [sent] keeps what the PC may not have applied yet: a date, negative for a removal.
 * Without dates ([dated] false), only presence counts.
 */
internal fun planSync(base:Map<String,Long>,local:Map<String,Long>,remote:Map<String,Long>,sent:Map<String,Long>,dated:Boolean):SyncPlan {
    val take=mutableSetOf<String>();val drop=mutableSetOf<String>()
    val send=mutableSetOf<String>();val erase=mutableSetOf<String>()
    val waiting=sent.toMutableMap()
    // An emptied or replaced archive must never empty the TV.
    val lost=remote.isEmpty() && base.isNotEmpty()
    for(key in base.keys+local.keys+remote.keys+sent.keys){
        val b=base[key];val l=local[key];val r=remote[key];val s=sent[key]
        when{
            l!=null && r!=null -> when{
                dated && r>l && r!=b -> {take.add(key);waiting.remove(key)}
                dated && l>r && l>(b?:0L) -> if(l>(s?:0L))send.add(key)
                s!=null && s<0 -> send.add(key)
                else -> waiting.remove(key)
            }
            l!=null -> when{
                b!=null && !(dated && l>b) && s==null -> if(!lost)drop.add(key)
                s==null || s<0 || dated && l>s -> send.add(key)
            }
            r!=null -> when{
                s!=null && s<0 -> if(dated && r>-s){take.add(key);waiting.remove(key)}
                s!=null && s>0 && b==null && (!dated || r<=s) -> erase.add(key)
                b==null || dated && r>b -> take.add(key)
                else -> erase.add(key)
            }
            // Added then removed here before the PC came back.
            s!=null && s>0 && b==null -> erase.add(key)
            else -> waiting.remove(key)
        }
    }
    return SyncPlan(take,drop,send,erase,waiting)
}

private val shared=Regex("[a-zA-Z0-9_.:-]{1,192}")
private fun shareable(id:String)=id.matches(shared) && !ServerItemRef.isServerId(id)
internal fun shelfKey(type:String,id:String)=kind(type)+"/"+id
private fun kind(type:String)=if(type.lowercase() in listOf("series","tv","show","anime"))"series" else "movie"
// Same keys as WatchProgressPreferences.
internal fun positionKey(id:String,season:Int?,episode:Int?)=if(season!=null && episode!=null)"${id}_s${season}e$episode" else id

private fun JsonObject.text(vararg names:String)=names.firstNotNullOfOrNull{str(it).ifBlank{null}}
private fun JsonObject.art(vararg names:String)=names.firstNotNullOfOrNull{n->str(n).takeIf{it.startsWith("https://")}}
private fun JsonObject.int(name:String)=str(name).toIntOrNull()

/** Titles of the PC archive, in the TV's own models. */
internal fun TvShelf.copyForTv():ShelfCopy {
    val saved=savedRows.mapNotNull{x->
        val id=x.text("id")?:return@mapNotNull null
        val name=x.text("name")?:return@mapNotNull null
        if(!shareable(id))return@mapNotNull null
        val type=kind(x.str("type"))
        shelfKey(type,id) to SavedLibraryItem(id,type,name,x.art("poster"),PosterShape.POSTER,x.art("banner","background"),
            x.text("description"),x.text("releaseInfo"),x.str("imdbRating").toFloatOrNull(),
            (x["genres"] as? JsonArray).orEmpty().mapNotNull{(it as? JsonPrimitive)?.contentOrNull},null,x.art("logo"),
            x.str("savedAtEpochMs").toLongOrNull()?:0L)
    }.toMap()
    val positions=positionRows.mapNotNull{x->
        val id=x.text("parentMetaId")?:return@mapNotNull null
        val duration=x.str("durationMs").toLongOrNull()?.takeIf{it>0}?:return@mapNotNull null
        val at=x.str("lastUpdatedEpochMs").toLongOrNull()?.takeIf{it>0}?:return@mapNotNull null
        if(!shareable(id))return@mapNotNull null
        val type=kind(x.text("parentMetaType","contentType").orEmpty())
        val season=x.int("seasonNumber");val episode=x.int("episodeNumber")
        if(type=="series" && (season==null || episode==null))return@mapNotNull null
        val place=if(x.flag("isCompleted"))duration else (x.str("lastPositionMs").toLongOrNull()?:0L).coerceIn(0L,duration)
        positionKey(id,season,episode) to WatchProgress(id,type,x.str("title"),x.art("poster"),x.art("background"),x.art("logo"),
            x.text("videoId")?:id,season,episode,x.text("episodeTitle"),place,duration,at)
    }.sortedBy{it.second.lastWatched}.toMap()
    val seen=seenRows.mapNotNull{x->
        val id=x.text("id")?:return@mapNotNull null
        if(!shareable(id))return@mapNotNull null
        val season=x.int("season");val episode=x.int("episode")
        positionKey(id,season,episode) to WatchedItem(id,kind(x.str("type")),x.str("name"),season,episode,
            x.str("markedAtEpochMs").toLongOrNull()?:0L,x.art("poster"),x.text("releaseInfo"))
    }.toMap()
    return ShelfCopy(saved,positions,seen)
}

private fun JsonObjectBuilder.title(id:String,type:String,name:String,poster:String?,background:String?,logo:String?){
    put("id",id);put("type",kind(type));put("name",name.ifBlank{id}.take(280))
    poster?.let{put("poster",it)};background?.let{put("background",it)};logo?.let{put("logo",it)}
}
private fun edit(kind:String,value:JsonObjectBuilder.()->Unit)=buildJsonObject{put("kind",kind);putJsonObject("value",value)}
private fun SavedLibraryItem.edit()=edit("shelf"){
    title(id,type,name,poster,background,logo)
    description?.let{put("description",it.take(1800))};releaseInfo?.let{put("releaseInfo",it)}
    putJsonArray("genres"){genres.take(8).forEach{add(it)}}
}
private fun WatchProgress.edit()=edit("progress"){
    title(contentId,contentType,name,poster,backdrop,logo)
    put("videoId",videoId.ifBlank{contentId})
    season?.let{put("seasonNumber",it)};episode?.let{put("episodeNumber",it)};episodeTitle?.let{put("episodeTitle",it)}
    put("lastPositionMs",position.coerceIn(0L,duration));put("durationMs",duration);put("isCompleted",isCompleted())
}
private fun WatchedItem.edit()=edit("progress"){
    title(contentId,contentType,title,poster,null,null)
    put("videoId",if(season!=null && episode!=null)"$contentId:$season:$episode" else contentId)
    season?.let{put("seasonNumber",it)};episode?.let{put("episodeNumber",it)}
    put("lastPositionMs",1);put("durationMs",1);put("isCompleted",true)
}
private val episodeKey=Regex("^(.+)_s(\\d+)e(\\d+)$")
private fun eraseShelf(key:String)=edit("shelf"){
    val id=key.substringAfter('/');title(id,key.substringBefore('/'),id,null,null,null);put("removed",true)
}
private fun erasePosition(key:String)=edit("progress"){
    val parts=episodeKey.matchEntire(key)?.groupValues
    val id=parts?.get(1)?:key
    title(id,if(parts==null)"movie" else "series",id,null,null,null)
    put("videoId",if(parts==null)id else id+":"+parts[2]+":"+parts[3])
    if(parts!=null){put("seasonNumber",parts[2].toInt());put("episodeNumber",parts[3].toInt())}
    put("removed",true)
}

/** Kept next to the Lounge session, one file per profile. */
internal class ShelfMarker(val owner:String,val slot:Int,val version:String,val base:List<Map<String,Long>>,val sent:List<Map<String,Long>>,
                           val held:List<Map<String,Long>> = List(3){emptyMap<String,Long>()}) {
    fun text()=buildJsonObject{
        put("owner",owner);put("slot",slot);put("version",version)
        listOf("base" to base,"sent" to sent,"held" to held).forEach{(name,maps)->
            putJsonArray(name){maps.forEach{m->addJsonObject{m.forEach{(k,v)->put(k,v)}}}}
        }
    }.toString()
    companion object {
        fun read(text:String?):ShelfMarker?=runCatching{
            val x=Json.parseToJsonElement(text!!).jsonObject
            fun maps(name:String)=x.getValue(name).jsonArray.map{m->m.jsonObject.mapValues{it.value.jsonPrimitive.long}}.also{check(it.size==3)}
            ShelfMarker(x.str("owner"),x.str("slot").toInt(),x.str("version"),maps("base"),maps("sent"),
                if("held" in x)maps("held") else List(3){emptyMap<String,Long>()})
        }.getOrNull()
    }
}
private fun ShelfCopy.dates()=listOf(saved.mapValues{1L},positions.mapValues{it.value.lastWatched},seen.mapValues{1L})

/** One round: read the archive if it changed, apply it here, then send what is new on this TV. */
internal suspend fun mirrorShelf(
    profile:Int,old:ShelfMarker?,store:ShelfStore,now:Long,valid:()->Boolean,
    info:JsonObject,shelf:suspend (JsonObject)->TvShelf?,send:suspend (List<JsonObject>)->Unit,keep:(ShelfMarker)->Unit
) {
    val owner=info.str("owner");val slot=info.str("slot").toIntOrNull()?:return
    val version=(info["head"] as? JsonObject)?.str("version")?.ifBlank{null}?:return
    val same=old!=null && old.owner==owner && old.slot==slot
    val empty=List(3){emptyMap<String,Long>()}
    val base=if(same)old!!.base else empty
    val fresh=if(same && old!!.version==version)null else (shelf(info)?:return).copyForTv()
    val remote=fresh?.dates()?:base
    val here=store.read(profile)
    val shareable=here.copyOfShareable()
    val local=shareable.dates()
    // A tracker position is neither a local removal nor a place to write PC progress.
    val external=here.positions.keys-shareable.positions.keys
    // Items left by a previous account were never sent. Removing one must not send a deletion.
    val previous=if(old!=null && !same)local else old?.held?:empty
    val held=List(3){i->previous[i].filter{(key,date)->local[i][key]==date && date>(remote[i][key]?:0L)}}
    val known=if(same)old!!.sent else empty
    val plans=List(3){i->planSync(base[i],local[i],remote[i],known[i]+held[i],i==1)}
    check(valid())
    if(fresh!=null){
        val change=ShelfChange(
            ShelfCopy(fresh.saved.filterKeys{it in plans[0].take},fresh.positions.filterKeys{it in plans[1].take && it !in external},fresh.seen.filterKeys{it in plans[2].take}),
            ShelfCopy(here.saved.filterKeys{it in plans[0].drop},here.positions.filterKeys{it in plans[1].drop},here.seen.filterKeys{it in plans[2].drop}))
        if(!change.isEmpty)store.apply(profile,change)
    }
    val sent=plans.mapIndexed{i,plan->(plan.sent-held[i].keys).toMutableMap()}
    sent[1].keys.removeAll(external)
    val nextBase=List(3){i->
        val snapshot=remote[i].ifEmpty{base[i]}
        if(i==1)snapshot-external else snapshot
    }
    fun save()=keep(ShelfMarker(owner,slot,version,nextBase,sent.map{it.toMap()},held))

    val done=mutableListOf<Triple<Int,String,Long>>()
    val edits=mutableListOf<JsonObject>()
    fun queue(part:Int,key:String,date:Long,value:JsonObject){done.add(Triple(part,key,date));edits.add(value)}
    plans[0].send.forEach{k->here.saved[k]?.let{queue(0,k,1L,it.edit())}}
    plans[0].erase.forEach{queue(0,it,-1L,eraseShelf(it))}
    plans[1].send.forEach{k->
        val x=here.positions[k]?:return@forEach
        // While a film plays, one position a minute is enough.
        if(x.duration>0 && (now-x.lastWatched>=12000 || x.lastWatched-(known[1][k]?:0L)>=60000))queue(1,k,x.lastWatched,x.edit())
    }
    plans[1].erase.filterNot{it in external}.forEach{queue(1,it,-now,erasePosition(it))}
    plans[2].send.forEach{k->
        val x=here.seen[k]?:return@forEach
        // A synthetic completion must never overwrite a real resume point or undo a removal.
        if(k in here.positions || k in remote[1] || k in plans[1].erase || (known[1][k]?:0L)<0){
            sent[2][k]=1L
            return@forEach
        }
        if(kind(x.contentType)=="movie" || (x.season!=null && x.episode!=null))queue(2,k,1L,x.edit())
    }
    if(fresh!=null || !same || held!=old?.held || sent[2]!=known[2])save()
    edits.chunked(20).forEachIndexed{index,part->
        check(valid())
        send(part)
        done.drop(index*20).take(part.size).forEach{(where,key,date)->sent[where][key]=date}
        save()
    }
}
private fun ShelfCopy.copyOfShareable()=ShelfCopy(
    saved.filterValues{shareable(it.id)},
    positions.filterValues{shareable(it.contentId) && it.source==WatchProgress.SOURCE_LOCAL},
    seen.filterValues{shareable(it.contentId)})

internal suspend fun syncLibrary(
    folder:File,profile:()->String?,token:(String)->String?,client:(String,()->Boolean)->FriendClient,store:ShelfStore
) {
    var info:JsonObject?=null
    var askedAt=0L
    var access:String?=null
    var retry=0L
    var films=false
    while(currentCoroutineContext().isActive){
        try{
            if(!FriendPresence.foreground.value){
                info=null
                FriendPresence.awaitForeground()
            }
            val account=profile()
            val key=account?.let(token)
            val slot=account?.substringAfterLast('|')?.toIntOrNull()
            if(account==null || key==null || slot==null || !FriendPresence.foreground.value){
                if(account==null || key==null)letterboxd.value=null
                info=null;delay(2000);continue
            }
            openLetterboxd(folder,account)
            fun valid()=profile()==account && token(account)==key
            val transport=client(key,::valid)
            val now=System.currentTimeMillis()
            if(info==null || access!=key || now-askedAt !in 0L..60000L){
                info=transport.call("f-vault-info");access=key;askedAt=now
                films=true
            }
            val file=File(folder,"shelf-"+friendStore(account))
            val head=info!!
            mirrorShelf(slot,ShelfMarker.read(file.takeIf{it.isFile}?.readText()),store,now,::valid,head,{transport.readShelf(it)},
                {edits->transport.call("f-library-save"){
                    put("owner",head.str("owner"));put("slot",head.str("slot").toInt());put("edits",JsonArray(edits))
                }},
                {marker->
                    val draft=File(folder,file.name+".new")
                    draft.writeText(marker.text())
                    check(draft.renameTo(file))
                })
            if(films){
                films=false
                transport.refreshLetterboxd(folder,account,head,::valid)
            }
            retry=0L
            delay(15000)
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            info=null
            retry=when((e as? FriendError)?.status){409->3000L;429->60000L;401,403,404,410,501->300000L;else->(retry*2).coerceIn(5000L,120000L)}
            delay(retry)
        }
    }
}
