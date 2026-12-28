package com.nawflix.friend

import com.google.gson.stream.JsonReader
import java.util.zip.GZIPInputStream
import android.util.Base64
import java.io.ByteArrayInputStream
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal data class RemoteMovie(val name:String,val id:String,val type:String,val detail:String,val time:Long,
    val season:Int?=null, val episode:Int?=null, val finished:Boolean=false)
internal class TvShelf(val library:List<RemoteMovie>,val watched:List<RemoteMovie>,val progress:List<RemoteMovie>,
    val lists:JsonArray,val addons:List<String>,val refused:Set<String> = emptySet(),
    val savedRows:List<JsonObject> = emptyList(),val positionRows:List<JsonObject> = emptyList(),val seenRows:List<JsonObject> = emptyList())

internal fun remoteMovie(row:JsonObject):RemoteMovie? {
    val name=row.str("name").ifBlank{row.str("title")}.take(180)
    val raw=row.str("id").ifBlank{row.str("parentMetaId")}
    val id=row.str("imdbId").takeIf{it.matches(Regex("tt[0-9]{5,12}"))} ?:raw
    val type=row.str("type").ifBlank{row.str("parentMetaType")}.lowercase()
    if(name.isBlank() || type !in listOf("movie","series","anime","tv") ||
        !id.matches(Regex("[a-zA-Z0-9_.:-]{1,192}")))return null
    val season=row.str("seasonNumber").ifBlank{row.str("season")}.toIntOrNull()
    val episode=row.str("episodeNumber").ifBlank{row.str("episode")}.toIntOrNull()
    val ms = row.str("lastPositionMs").toLongOrNull() ?: 0L
    val duration = row.str("durationMs").toLongOrNull() ?: 0L
    val finished = row.flag("isCompleted") || (row.str("progressPercent").toFloatOrNull() ?: 0f) >= 90f ||
        (duration >= 121000L && ms.toDouble() / duration >= 0.9)
    val position=ms/60000
    val label=listOfNotNull(if(season!=null && episode!=null)"S$season · E$episode" else null,
        if(position>0)"$position min" else null).joinToString(" · ")
    return RemoteMovie(name,id,type,label,listOf("lastUpdatedEpochMs","savedAtEpochMs","markedAtEpochMs")
        .firstNotNullOfOrNull{row.str(it).toLongOrNull()}?:0L,season,episode,finished)
}

// Decode the desktop snapshot one store at a time. Never install a Windows preferences file on TV.
internal fun decodeShelf(bytes:ByteArray,slot:Int):TvShelf{
    require(slot in 1..6)
    val fields=mapOf("nuvio_library" to "library","nuvio_watched" to "watched",
        "nuvio_watch_progress" to "watch_progress","nawflix" to "playlists","nuvio_addons" to "installed_addon_urls")
    val kept=mutableMapOf<String,String>()
    var profile=0
    var schema=0
    val limited=object:java.io.FilterInputStream(GZIPInputStream(ByteArrayInputStream(bytes))){
        var left=48*1024*1024
        override fun read():Int=super.read().also{if(it>=0)check(--left>=0)}
        override fun read(b:ByteArray,off:Int,len:Int):Int=super.read(b,off,len).also{if(it>0){left-=it;check(left>=0)}}
    }
    JsonReader(limited.reader(Charsets.UTF_8)).use{r->
        r.beginObject()
        while(r.hasNext())when(r.nextName()){
            "schema"->schema=r.nextInt()
            "profile"->{
                r.beginObject()
                while(r.hasNext())if(r.nextName()=="profile_index")profile=r.nextInt() else r.skipValue()
                r.endObject()
            }
            "data"->{
                r.beginObject()
                while(r.hasNext()){
                    val field=fields[r.nextName()]
                    if(field==null){r.skipValue();continue}
                    r.beginObject()
                    while(r.hasNext()) {
                        val key=r.nextName()
                        when {
                            key==field+"_"+slot -> kept[field]=r.nextString()
                            field=="playlists" && key=="extras_refused_"+slot -> kept["extras_refused"]=r.nextString()
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                }
                r.endObject()
            }
            else->r.skipValue()
        }
        r.endObject()
        check(r.peek()==com.google.gson.stream.JsonToken.END_DOCUMENT)
    }
    check(schema==1 && profile==slot)
    fun rows(key:String,field:String="items"):JsonArray{
        val value=kept.remove(key)?.takeIf{it.isNotBlank()}?:return JsonArray(emptyList())
        val parsed=Json.parseToJsonElement(value)
        return (parsed as? JsonArray)?:((parsed as? JsonObject)?.get(field) as? JsonArray)?:JsonArray(emptyList())
    }
    fun objects(key:String,field:String="items")=rows(key,field).mapNotNull{it as? JsonObject}
    fun List<JsonObject>.titles()=mapNotNull(::remoteMovie).sortedByDescending{it.time}
    val savedRows=objects("library")
    val seenRows=objects("watched")
    val positionRows=objects("watch_progress","entries")
    val library=savedRows.titles()
    val watched=seenRows.titles()
    val progress=positionRows.titles()
    val playlists=rows("playlists")
    val addons=rows("installed_addon_urls").mapNotNull{(it as? JsonPrimitive)?.contentOrNull}.distinct().filter{
        runCatching{val uri=java.net.URI(it);uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.fragment==null}.getOrDefault(false)
    }
    val refused=rows("extras_refused").mapNotNull{(it as? JsonPrimitive)?.contentOrNull?.lowercase()}.toSet()
    return TvShelf(library,watched,progress,playlists,addons,refused,savedRows,positionRows,seenRows)
}

internal suspend fun FriendClient.readShelf(known:JsonObject?=null):TvShelf?=withContext(Dispatchers.IO){
    val info=known ?: call("f-vault-info")
    val head=info["head"] as? JsonObject?:return@withContext null
    val slot=info.str("slot").toInt()
    val version=head.str("version")
    val parts=head.str("parts").toInt()
    check(parts in 1..64 && slot in 1..6)
    val encoded=StringBuilder()
    val hashes=StringBuilder()
    repeat(parts){index->
        val r=call("f-vault-read"){put("part",index);put("version",version)}
        val part=r.str("payload")
        check(part.length in 1..196608 && fingerprint(part)==r.str("stamp"))
        hashes.append(r.str("stamp"))
        encoded.append(part)
    }
    check(fingerprint(hashes.toString())==head.str("stamp"))
    val shelf=decodeShelf(Base64.decode(encoded.toString(),Base64.DEFAULT),slot)
    val current=call("f-vault-info")
    check(current.str("owner")==info.str("owner") && current.str("slot")==slot.toString() &&
        (current["head"] as? JsonObject)?.str("version")==version)
    shelf
}
