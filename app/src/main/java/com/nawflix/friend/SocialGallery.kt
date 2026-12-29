package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal val tourStops=listOf(
    "Amis" to "Ajoute un ami avec son pseudo et ses quatre chiffres. Ses dernières séances apparaîtront ici s’il les partage.",
    "Groupes" to "Ouvre un salon pour proposer un film. À deux, tirez au sort. À partir de trois, votez sur les affiches.",
    "Soirée" to "Choisis une date dans le calendrier pour inviter des amis ou ton groupe.",
    "Activité" to "Parcours ton Rewind et découvre les coups de cœur de tes amis chaque semaine.",
    "Profil" to "Clique sur ton identifiant pour le copier. Retrouve tes notes dans Mon historique et le partage dans les réglages à gauche."
)

@Composable
internal fun Guide(index:Int,next:(Int)->Unit,finish:()->Unit){
    val step=tourStops[index]
    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        if(!LocalSmall.current)com.nuvio.tv.ui.components.MokaFigure(.83f,com.nuvio.tv.ui.components.MokaPose.WELCOME,Modifier.size(86.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Short(step.first+"   "+(index+1)+"/"+tourStops.size,16,pink)
            Label(step.second,14,pale)
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            if(index==tourStops.lastIndex)Button("Terminer",accent=true,click=finish)
            else{
                Button("Suivant",accent=true){next(index+1)}
                TextAction("Passer",action=finish)
            }
        }
    }
}

internal suspend fun recentFilms(client:FriendClient):List<JsonObject> =
    client.call("f-history"){put("scope","feed");put("id","")}.rows("entries")
        // One card per friend and title: six episodes of a series are one evening.
        .distinctBy{it.str("name")+"/"+it.str("caption").substringBefore(" · S")}

@Composable
internal fun RecentlyWatched(client:FriendClient,token:String,revision:Long){
    var entries by remember(token){mutableStateOf(LastLounge.filmsOf(token))}
    var detail by remember{mutableStateOf("")}
    LaunchedEffect(revision){
        // The page opened on what it showed last: the "state" call under way brings the next revision.
        if(revision==0L && entries.isNotEmpty())return@LaunchedEffect
        try{entries=recentFilms(client);LastLounge.keepFilms(token,entries)}
        catch(e:CancellationException){throw e}
        catch(_:Exception){entries=emptyList()}
    }
    if(entries.isEmpty())return
    Section("Dernières séances")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(13.dp)){
        entries.forEach{item->
            val id=item.str("id")
            val title=item.str("caption")
            val name=item.str("name")
            val size=if(LocalSmall.current)94 else 118
            val stars=item.str("stars").toIntOrNull()
            Column(Modifier.width(size.dp).semantics{contentDescription=title+" par "+name}
                .clickable{detail=if(detail==id)"" else id},verticalArrangement=Arrangement.spacedBy(3.dp)){
                Box(Modifier.padding(bottom=12.dp)){
                    TitleArt(title,item.str("imdb"),size)
                    Box(Modifier.align(Alignment.BottomStart).offset(5.dp,11.dp).background(night,CircleShape).padding(2.dp)){
                        Face(item.str("avatar"),name,30)
                    }
                }
                Short(name,14,pale)
                when{
                    item.flag("hidden")->Short("Note surprise",12,muted,false)
                    stars!=null->Short("★".repeat(stars.coerceIn(0,5)),15,pink)
                    else->Short(title,12,muted,false)
                }
            }
        }
    }
    entries.find{it.str("id")==detail}?.let{
        val time=it.str("viewed").toLongOrNull()?.let{v->localDate(v,"d MMMM 'à' HH:mm")}.orEmpty()
        Label(it.str("name")+" a regardé "+it.str("caption")+" le "+time,15,pale)
    }
}

@Composable
internal fun FriendGallery(friends:List<JsonObject>,open:(String)->Unit){
    val sorted=friends.sortedByDescending{it.flag("online")}
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val columns=when{
            friends.size<3 || maxWidth<660.dp->1
            maxWidth>=1040.dp && friends.size>=6->3
            else->2
        }
        Column(verticalArrangement=Arrangement.spacedBy(16.dp)){
            sorted.chunked(columns).forEach{line->
                Row(horizontalArrangement=Arrangement.spacedBy(16.dp)){
                    line.forEach{friend->
                        val id=friend.str("id")
                        val status=when{
                            friend.str("title").isNotBlank()->"Regarde "+friend.str("title")
                            friend.flag("available")->"Libre pour une séance"
                            friend.flag("online")->"En ligne"
                            else->"Hors ligne"
                        }
                        key(id){
                            Column(Modifier.weight(1f).clip(field).clickable(onClickLabel="Ouvrir la carte de "+friend.str("name")){open(id)}){
                                ProfileCover(friend,friend.str("name"),friend.str("portrait"),status)
                            }
                        }
                    }
                    repeat(columns-line.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}
