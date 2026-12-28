package com.nawflix.friend

import com.nuvio.tv.domain.model.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LibraryCloudTest {
    private fun plan(base:Map<String,Long>,local:Map<String,Long>,remote:Map<String,Long>,sent:Map<String,Long> = emptyMap(),dated:Boolean=false)=
        planSync(base,local,remote,sent,dated)
    private val a=mapOf("a" to 1L)
    private val none=emptyMap<String,Long>()

    @Test fun firstMeetingKeepsBothLibraries(){
        val p=plan(none,mapOf("tv" to 1L),mapOf("pc" to 1L))
        assertEquals(setOf("pc"),p.take);assertEquals(setOf("tv"),p.send)
        assertTrue(p.drop.isEmpty() && p.erase.isEmpty())
    }
    @Test fun removalsGoBothWays(){
        val kept=mapOf("b" to 1L)
        assertEquals(setOf("a"),plan(a+kept,a+kept,kept).drop)
        assertEquals(setOf("a"),plan(a,none,a).erase)
        // Already told the PC: wait, and never bring the title back.
        val waiting=plan(a,none,a,mapOf("a" to -5L))
        assertTrue(waiting.erase.isEmpty() && waiting.take.isEmpty())
        assertEquals(-5L,waiting.sent["a"])
    }
    @Test fun pcTurnedOffDoesNotLoseTvTitles(){
        val p=plan(none,a,none,a)
        assertTrue(p.drop.isEmpty() && p.send.isEmpty())
        assertEquals(setOf("a"),plan(none,none,none,a).erase)
        // Added, removed, then the PC applies the addition first.
        assertTrue(plan(none,none,a,mapOf("a" to -1L)).take.isEmpty())
        // Added again before the PC heard about the removal.
        assertEquals(setOf("a"),plan(a,a,a,mapOf("a" to -1L)).send)
    }
    @Test fun emptiedArchiveNeverEmptiesTheTv(){
        val many=(1..9).associate{"$it" to 1L}
        assertTrue(plan(many,many,none).drop.isEmpty())
        // Even a single title: an empty list says nothing about what was removed.
        assertTrue(plan(a,a,none).drop.isEmpty())
        assertTrue(plan(a,a,none,dated=true).drop.isEmpty())
    }
    @Test fun addedThenRemovedNeverComesBack(){
        val p=plan(none,none,a,a)
        assertEquals(setOf("a"),p.erase);assertTrue(p.take.isEmpty())
        // The PC has a newer position than the one sent from here: it stays.
        assertEquals(setOf("a"),plan(none,none,mapOf("a" to 30L),mapOf("a" to 20L),true).take)
    }
    @Test fun latestPositionWins(){
        fun at(b:Long?,l:Long?,r:Long?,s:Long?=null):SyncPlan {
            fun m(v:Long?)=v?.let{mapOf("a" to it)}.orEmpty()
            return plan(m(b),m(l),m(r),m(s),true)
        }
        assertEquals(setOf("a"),at(10,10,20).take)
        assertEquals(setOf("a"),at(10,20,10).send)
        assertTrue(at(10,20,10,20).send.isEmpty())
        val other=mapOf("b" to 1L)
        assertEquals(setOf("a"),plan(mapOf("a" to 10L)+other,mapOf("a" to 10L)+other,other,dated=true).drop)
        assertEquals(setOf("a"),at(10,20,null).send)
        assertEquals(setOf("a"),at(10,null,10).erase)
        assertEquals(setOf("a"),at(10,null,30,-20).take)
        assertTrue(at(10,null,10,-20).take.isEmpty())
    }

    private class Memory(var copy:ShelfCopy):ShelfStore {
        override suspend fun read(profile:Int)=copy
        override suspend fun apply(profile:Int,change:ShelfChange){
            copy=ShelfCopy(copy.saved-change.drop.saved.keys+change.add.saved,copy.positions-change.drop.positions.keys+change.add.positions,
                copy.seen-change.drop.seen.keys+change.add.seen)
        }
    }
    private fun film(id:String)=SavedLibraryItem(id,"movie","Film $id",null,PosterShape.POSTER,null,null,null,null,emptyList(),"https://private.example/token")
    private fun info(version:String,owner:String="o".repeat(64))=buildJsonObject{put("owner",owner);put("slot",1);putJsonObject("head"){put("version",version)}}
    private fun archive(vararg ids:String,position:Long?=null)=TvShelf(emptyList(),emptyList(),emptyList(),JsonArray(emptyList()),emptyList(),
        savedRows=ids.map{buildJsonObject{put("id",it);put("type","movie");put("name","PC $it");put("poster","http://insecure/x.jpg")}},
        positionRows=listOfNotNull(position?.let{buildJsonObject{put("parentMetaId","tt5");put("parentMetaType","series");put("videoId","tt5:1:2")
            put("title","Série");put("seasonNumber",1);put("episodeNumber",2);put("lastPositionMs",it);put("durationMs",1000000);put("lastUpdatedEpochMs",500)}}))

    @Test fun wholeRoundTrip()=runTest {
        val tv=Memory(ShelfCopy(mapOf("movie/tt1" to film("tt1"))))
        var marker:ShelfMarker?=null
        val sent=mutableListOf<JsonObject>()
        suspend fun round(version:String,pc:TvShelf,now:Long=100000,owner:String="o".repeat(64))=
            mirrorShelf(1,marker,tv,now,{true},info(version,owner),{pc},{sent.addAll(it)},{marker=ShelfMarker.read(it.text())})
        round("v1",archive("tt2",position=300000))
        assertEquals(setOf("movie/tt1","movie/tt2"),tv.copy.saved.keys)
        assertNull(tv.copy.saved.getValue("movie/tt2").poster)
        assertEquals(300000L,tv.copy.positions.getValue("tt5_s1e2").position)
        assertEquals("tt1",sent.single().getValue("value").jsonObject.str("id"))
        assertFalse(sent.toString().contains("private"))
        sent.clear();round("v1",archive());assertTrue(sent.isEmpty())
        // The PC applied it, then removes its own title.
        round("v2",archive("tt1","tt2",position=300000));round("v3",archive("tt1",position=300000))
        assertEquals(setOf("movie/tt1"),tv.copy.saved.keys)
        assertTrue(sent.isEmpty())
        // Watching goes on here.
        val next=tv.copy.positions.getValue("tt5_s1e2").copy(position=600000,lastWatched=90000)
        tv.copy=ShelfCopy(tv.copy.saved,mapOf("tt5_s1e2" to next))
        round("v3",archive(),now=95000,owner="o".repeat(64))
        assertEquals(1,sent.size)
        sent.clear();round("v3",archive(),now=110000);assertTrue(sent.isEmpty())
        // Another account: nothing from the first one leaves the TV.
        round("w1",archive("tt9"),owner="p".repeat(64))
        assertTrue(sent.isEmpty())
        assertTrue("movie/tt9" in tv.copy.saved)
        // Removing a title left by the first account says nothing to the second one.
        tv.copy=ShelfCopy(tv.copy.saved-"movie/tt1",tv.copy.positions)
        round("w2",archive("tt9","tt1"),owner="p".repeat(64))
        assertFalse(sent.any{it.getValue("value").jsonObject.str("removed")=="true"})
    }
    @Test fun serverAndDiskTitlesStayHere(){
        val pc=TvShelf(emptyList(),emptyList(),emptyList(),JsonArray(emptyList()),emptyList(),
            savedRows=listOf(buildJsonObject{put("id","C:\\films\\a.mkv");put("type","movie");put("name","A")}))
        assertTrue(pc.copyForTv().saved.isEmpty())
    }

    @Test fun filmsKeepTheirDatesStarsAndChosenPages(){
        val data=mapOf(
            "watched" to listOf(listOf("Exit 8","2025","2026-12-26"),listOf("Dune","2021","2026-01-02")),
            "ratings" to listOf(listOf("Exit 8","2025","","4.5")),"likes" to listOf(listOf("Dune","2021")),
            "watchlist" to listOf(listOf("Heat","1995")),"reviews" to listOf(listOf("Dune","2021","2026-01-02","","","","Superbe")),
            "fiches" to listOf(listOf("Dune","2021","tt1160419","movie","Dune : Première partie","2021","https://example.org/p.jpg")))
        val local=listOf(WatchedItem("tt9","movie","Alien",watchedAt=5,releaseInfo="1979"),WatchedItem("tt8","series","Lost",1,1,9))
        val seen=filmShelf("seen",data,local)
        assertEquals(listOf("Exit 8","Dune : Première partie","Alien"),seen.map{it.name})
        assertEquals("26 déc. 2026 · ★ 4,5",seen[0].note)
        assertEquals("tt1160419",seen[1].id)
        assertEquals("tt9",seen[2].id)
        assertTrue(seen.all{it.seen})
        assertFalse(filmShelf("watchlist",data,local).single().seen)
        assertEquals("Superbe",filmShelf("reviews",data,local).single().text)
        assertEquals(listOf("ratings","likes","reviews","watched","watchlist"),lbTabs(data).keys.toList())
    }
    @Test fun aFilmIsNeverGuessed(){
        val found=listOf(com.nuvio.tv.data.mediaserver.disk.DiskCandidate("tt1","Heat",1986),com.nuvio.tv.data.mediaserver.disk.DiskCandidate("tt2","Heat",1995))
        assertEquals("tt2",sameFilm(LbFilm("Heat","1995"),found)?.imdb)
        assertNull(sameFilm(LbFilm("Heat","2001"),found))
    }
}
