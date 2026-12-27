package com.nawflix.friend

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.*
import org.junit.Test
import org.junit.Assert.*
import com.nuvio.tv.domain.model.Playlist
import com.nuvio.tv.domain.model.mergedWith

class TvShelfTest {
    private fun sample(schema:Int=1):ByteArray {
        val item=buildJsonObject{put("id","tt1234567");put("type","movie");put("name","Test")}
        val progress=buildJsonObject{
            put("title","Épisode");put("parentMetaId","tt2345678");put("parentMetaType","series")
            put("seasonNumber",2);put("episodeNumber",3);put("lastPositionMs",125000)
        }
        val payload=buildJsonObject{
            put("schema",schema)
            putJsonObject("profile"){put("profile_index",2)}
            putJsonObject("data"){
                putJsonObject("nuvio_library"){
                    put("library_1","autre profil")
                    put("library_2",buildJsonObject{putJsonArray("items"){add(item)}}.toString())
                }
                putJsonObject("nuvio_watch_progress"){
                    put("watch_progress_2",buildJsonObject{putJsonArray("entries"){add(progress)}}.toString())
                }
                putJsonObject("nuvio_watched"){put("watched_2",JsonArray(listOf(item)).toString())}
                putJsonObject("nawflix"){put("playlists_2",buildJsonArray{addJsonObject{put("name","Séries")}}.toString())}
                putJsonObject("nuvio_addons"){
                    put("installed_addon_urls_2",buildJsonArray{
                        add("https://example.org/a");add("file:///pc");add("http://example.org/b")
                        add("https://user@example.org/path");add("https://example.org/a")
                    }.toString())
                }
            }
        }
        val out=ByteArrayOutputStream()
        GZIPOutputStream(out).use{it.write(payload.toString().toByteArray())}
        return out.toByteArray()
    }
    @Test fun ratingOnlyDuringCredits(){
        assertTrue(ratingWindow(true,3000000,4200000))
        assertFalse(ratingWindow(false,4190000,4200000))
        assertFalse(ratingWindow(null,3900000,4200000))
        assertTrue(ratingWindow(null,4100000,4200000))
        assertFalse(ratingWindow(null,4200000,4200000))
        assertFalse(ratingWindow(null,5000,10000))
    }
    @Test fun profileIsolation(){
        assertThrows(IllegalStateException::class.java){decodeShelf(sample(),1)}
        assertThrows(IllegalStateException::class.java){decodeShelf(sample(9),2)}
        assertThrows(IllegalArgumentException::class.java){decodeShelf(sample(),0)}
    }
    @Test fun libraryAndProgress(){
        val shelf=decodeShelf(sample(),2)
        assertEquals("Test",shelf.library.single().name)
        assertEquals("tt1234567",shelf.watched.single().id)
        assertEquals("S2 · E3 · 2 min",shelf.progress.single().detail)
        assertEquals("Séries",shelf.lists.single().jsonObject.str("name"))
        assertEquals(listOf("https://example.org/a"),shelf.addons)
    }
    @Test fun protectsTvPlaylists(){
        val tv=listOf(Playlist("a","Ma liste"))
        val pc=listOf(Playlist("a","Autre nom"),Playlist("b","Ma liste"),Playlist("c","Nouvelle"))
        val result=tv+tv.mergedWith(pc).drop(tv.size)
        assertEquals(listOf("Ma liste","Nouvelle"),result.map{it.name})
    }
}
