package com.nawflix.friend

import com.nuvio.tv.data.mediaserver.disk.DiskCandidate
import com.nuvio.tv.data.mediaserver.disk.DiskNames
import com.nuvio.tv.domain.model.*
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*

// The Letterboxd export is imported on the PC, where the file is. The TV shows it.
internal typealias FilmRows=Map<String,List<List<String>>>
internal data class LbFilm(val name:String,val year:String)
/** [seen] ticks the card; [note] is the date, stars and heart; [text] the review. */
internal data class FilmTile(val film:LbFilm,val id:String?,val type:String,val name:String,val poster:String?,val seen:Boolean,val note:String,val text:String)
internal class LetterboxdData(val account:String,val rows:FilmRows)
internal val letterboxd=MutableStateFlow<LetterboxdData?>(null)

private fun List<String>.film()=LbFilm(getOrNull(0).orEmpty(),getOrNull(1).orEmpty())
internal fun lbTabs(data:FilmRows):Map<String,String> = linkedMapOf(
    "ratings" to "Notes","diary" to "Journal","likes" to "J’aime","reviews" to "Critiques","watched" to "Films vus","watchlist" to "Watchlist"
).apply{data.keys.filter{it.startsWith("list:")}.forEach{put(it,it.drop(5))}}.filterKeys{!data[it].isNullOrEmpty()}

private val months=listOf("janv.","févr.","mars","avr.","mai","juin","juil.","août","sept.","oct.","nov.","déc.")
/** 2026-12-26 becomes 26 déc. 2026. */
internal fun filmDate(iso:String):String {
    val (year,month,day)=iso.split('-').mapNotNull{it.toIntOrNull()}.takeIf{it.size==3}?:return iso
    return "$day ${months.getOrNull(month-1)?:return iso} $year"
}

/** [section] is "seen", "watchlist" or a tab of [lbTabs]. [local] are the films finished in Lounge. */
internal fun filmShelf(section:String,data:FilmRows,local:List<WatchedItem>):List<FilmTile> {
    // Titles chosen by hand on the PC: name, year, id, type, title, release, poster.
    val chosen=data["fiches"].orEmpty().filter{it.size>=7}.associateBy{it.film()}
    val names=chosen.values.associate{it[2] to it.film()}
    fun localFilm(item:WatchedItem)=names[item.contentId]?:LbFilm(item.title,item.releaseInfo.orEmpty().take(4))
    val mine=local.filter{it.contentType=="movie" && it.title.isNotBlank()}.sortedByDescending{it.watchedAt}
        .distinctBy(::localFilm).associateBy(::localFilm)
    val history=(data["watched"].orEmpty()+data["diary"].orEmpty()).sortedByDescending{it.getOrNull(2)}.distinctBy{it.film()}
    val seen=mine.keys+history.map{it.film()}
    val ratings=data["ratings"].orEmpty().associateBy{it.film()}
    val likes=data["likes"].orEmpty().map{it.film()}.toSet()
    val rows=when(section){
        "seen"->(history+mine.keys.map{listOf(it.name,it.year)}).distinctBy{it.film()}
        "watchlist"->data[section].orEmpty().distinctBy{it.film()}
        "ratings"->data[section].orEmpty().sortedByDescending{it.getOrNull(3)?.toDoubleOrNull()}
        "diary","reviews"->data[section].orEmpty().sortedByDescending{it.getOrNull(2)}
        else->data[section].orEmpty()
    }
    return rows.map{row->
        val film=row.film()
        val stars=row.getOrNull(3)?.ifBlank{null}?:ratings[film]?.getOrNull(3)
        val note=listOfNotNull(row.getOrNull(2)?.ifBlank{null}?.let(::filmDate),stars?.let{"★ "+it.replace('.',',')},
            if(film in likes)"♥" else null,if(row.getOrNull(4)=="Yes")"Revu" else null).joinToString(" · ")
        val card=chosen[film];val own=mine[film]?.takeIf{card==null || card[2]==it.contentId}
        FilmTile(film,card?.get(2)?:own?.contentId,card?.get(3)?:"movie",card?.get(4)?:film.name,
            card?.get(6)?.ifBlank{null}?:own?.poster,film in seen,note,row.getOrNull(6).orEmpty())
    }
}
/** Same title and same year, never a guess. */
internal fun sameFilm(film:LbFilm,found:List<DiskCandidate>):DiskCandidate? {
    val name=DiskNames.normalize(film.name).ifBlank{return null}
    return found.filter{DiskNames.normalize(it.name)==name && (film.year.isBlank() || it.year?.toString()==film.year)}
        .distinctBy{it.imdb}.singleOrNull()
}

private fun file(folder:File,account:String)=File(folder,"films-"+friendStore(account))
/** The copy of the last visit is shown at once, then refreshed. */
internal fun openLetterboxd(folder:File,account:String) {
    if(letterboxd.value?.account!=account)letterboxd.value=LetterboxdData(account,read(folder,account).second)
}
private fun read(folder:File,account:String):Pair<Long,FilmRows> = runCatching {
    val x=Json.parseToJsonElement(file(folder,account).readText()).jsonObject
    x.str("revision").toLong() to rows(x.getValue("data"))
}.getOrDefault(0L to emptyMap())
private fun rows(x:JsonElement):FilmRows=x.jsonObject.mapValues{(_,v)->v.jsonArray.map{r->r.jsonArray.map{it.jsonPrimitive.content}}}

internal suspend fun FriendClient.refreshLetterboxd(folder:File,account:String,info:JsonObject,valid:()->Boolean) {
    val base=read(folder,account).first
    val answer=call("f-letterboxd"){put("owner",info.str("owner"));put("slot",info.str("slot").toInt());put("base",base)}
    val data=answer["data"]?:return
    val next=rows(data)
    if(!valid())return
    file(folder,account).writeText(buildJsonObject{put("revision",answer.str("revision"));put("data",data)}.toString())
    letterboxd.value=LetterboxdData(account,next)
}
