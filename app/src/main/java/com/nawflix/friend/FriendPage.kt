package com.nawflix.friend

import com.nuvio.tv.core.party.PartyRepository
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal typealias OpenParty=(String)->Unit
internal val banners=linkedMapOf("" to "Sobre","blade-runner" to "Blade Runner 2049","arrakis" to "Dune",
    "arrival" to "Premier contact","interstellar" to "Interstellar","got" to "Game of Thrones")

@Composable
internal fun FriendPage(repo:PartyRepository,identity:()->String?,load:(String)->String?,save:(String,String)->Unit,
                        watch:OpenParty,settings:()->Unit,tv:Boolean=false,profileName:()->String={""},privacy:Boolean=false){
    var owner by remember{mutableStateOf(identity())}
    val focus=remember{FocusRequester()}
    LaunchedEffect(Unit){
        if(tv){withFrameNanos{};runCatching{focus.requestFocus()}}
        while(isActive){delay(800);FriendPresence.awaitForeground();owner=identity()}
    }
    val current=owner
    var access by remember(current){mutableStateOf(current!=null && FriendAccess.read(load(friendStore(current)))!=null)}
    if(current!=null && !access){
        key(current){TvSignIn(repo,current,{identity()==current},save){access=true}}
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0D0D11))
        .padding(start=if(tv)48.dp else 26.dp,end=if(tv)48.dp else 38.dp,
                 top=if(tv)0.dp else 23.dp,bottom=8.dp),contentAlignment=Alignment.TopCenter) {
        val small=maxWidth<770.dp
        CompositionLocalProvider(LocalSmall provides small,LocalTv provides tv) {
            Column(Modifier.widthIn(max=1110.dp).fillMaxSize(),verticalArrangement=Arrangement.spacedBy(if(tv)8.dp else 14.dp)){
                if(current==null)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.weight(1f)){com.nuvio.tv.ui.components.LoungeWordmark(pink,Modifier.width(136.dp))}
                    if(repo.available.collectAsState().value)
                        Button("Lounge Together",Modifier.focusRequester(focus),icon=Icons.Outlined.LiveTv){watch("")}
                    else if(current!=null)Button("Paramètres",Modifier.focusRequester(focus),icon=Icons.Outlined.Settings){settings()}
                }
                if(current==null) {
                    Feature("arrakis","Tes amis sur Lounge","Sélectionne un profil local pour ouvrir Lounge.") {
                        Button("Ouvrir les réglages",if(!repo.available.value)Modifier.focusRequester(focus) else Modifier,accent=true){settings()}
                    }
                } else key(current){
                    Portraits{
                        FriendSpace(repo,current,{identity()==current},load,save,{access=false;owner=identity()},watch,settings,profileName(),!privacy,privacy)
                    }
                }
            }
        }
    }
}

internal fun JsonObject.films()=(get("favorites") as? JsonArray).orEmpty().mapNotNull{(it as? JsonPrimitive)?.contentOrNull}

@Composable
internal fun Banner(id:String,name:String,favorites:List<String>){
    Scene(id,height=144,compact=true){
        Short(name,25)
        if(favorites.isNotEmpty()){
            Label("Coups de cœur",14,pink,true)
            Label(favorites.joinToString(", "),15,pale)
        }
    }
}

@Composable
internal fun Visit(friend:JsonObject,room:String,watch:OpenParty,send:(String,String)->Unit){
    val now=friend.str("title")
    val name=friend.str("name")
    val invited=friend.str("room").isNotBlank()
    val waiting=friend.flag("waiting")
    val canAsk=friend.flag("allowJoin") && friend.flag("online")
    if(now.isBlank() && !waiting && !canAsk && room.isBlank() && !invited && !friend.flag("offered"))return
    LoungeBubble{
        if(now.isNotBlank()){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                TitleArt(now,featuredTitles.find{filmKey(it.title)==filmKey(now)}?.id.orEmpty(),42)
                Column(Modifier.weight(1f)){
                    Short("En ce moment",13,pink)
                    Short(now,18)
                }
            }
        }
        when{
            invited->Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Button("Rejoindre",accent=true,icon=Icons.Outlined.PlayArrow){watch(friend.str("room"))}
                Button("Décliner"){send("door","")}
            }
            friend.flag("offered")->Button("Annuler l’invitation",icon=Icons.Outlined.Close){send("door","")}
            waiting && friend.flag("asked")->Button("Annuler ma demande"){send("door","")}
            waiting->{
                Label("$name souhaite te rejoindre.",17,pink,true)
                if(room.isNotBlank()) Button("Accepter",accent=true){send("door",room)}
                else Label("Lance ton film et ouvre Lounge dans le lecteur pour accepter.",14)
                Button("Refuser la demande"){send("door","")}
            }
            room.isNotBlank()->Button("Inviter dans ma séance",accent=true,icon=Icons.Outlined.PersonAdd){send("offer",room)}
            canAsk->Button("Demander à rejoindre",accent=true,icon=Icons.Outlined.LiveTv){send("knock","")}
        }
    }
}

@Composable
internal fun Ranking(client:FriendClient,weekly:Boolean,revision:Long,compare:String=""){
    var info by remember(weekly,compare){mutableStateOf<JsonObject?>(null)}
    var error by remember{mutableStateOf(false)}
    LaunchedEffect(revision,weekly,compare){
        try {
            info=client.call(if(compare.isNotEmpty())"f-compare" else if(weekly)"f-sunday" else "f-top"){
                if(compare.isNotEmpty()) put("caption",compare)
            }
            error=false
        } catch(e:CancellationException){throw e}
        catch(_:Exception){error=true;info=null}
    }
    if(error){Label("Notes indisponibles pour le moment.");return}
    val data=info?:run{if(compare.isBlank())PendingScene();return}
    val entries=data.rows("entries")
    if(compare.isEmpty()){
        val empty=entries.isEmpty()
        if(weekly){
            val end=data.str("sunday").toLongOrNull() ?: run{Label("Récap indisponible.");return}
            val f=SimpleDateFormat("d MMMM",Locale.FRANCE).apply{timeZone=java.util.TimeZone.getTimeZone("UTC")}
            val range="Du ${f.format(Date(end-604800000L))} au ${f.format(Date(end-86400000L))}"
            Feature("sunday","Le récap du dimanche",
                if(empty)"Aucune note partagée cette semaine. Retrouve ici les coups de cœur de tes amis chaque dimanche."
                else "Les films et séries préférés de tes amis cette semaine.",
                date=range,height=if(empty)310 else 210){
                if(empty && !LocalHasFriends.current)OpenInvite()
            }
        }else{
            Feature("vote","Le top de tes amis",
                if(empty)"Les films et séries les mieux notés par tes amis apparaîtront ici dès qu’ils partageront leurs notes."
                else "Le classement de tes amis, selon leurs notes.",height=if(empty)288 else 190){
                if(empty && !LocalHasFriends.current)OpenInvite()
            }
        }
    }
    entries.forEachIndexed{rank,entry->
        val people=entry.rows("people")
        Column(Modifier.fillMaxWidth().background(surface,field).padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                if(compare==""){Short((rank+1).toString(),22,pink);TitleArt(entry.str("caption"))}
                Box(Modifier.weight(1f)){Short(entry.str("caption"),17)}
                if(entry.str("average").isNotEmpty())Short("★ "+entry.str("average").replace('.',',')+"/5",16,pink)
                else Short("Note masquée",13,muted)
                if(compare.isEmpty())Short(entry.str("votes")+" vote"+if(people.size==1)"" else "s",13,muted)
            }
            if(weekly && !entry.flag("watched"))Short("À découvrir",14,pink)
            if(entry.str("mine").isNotEmpty())Short("Toi   ★ "+entry.str("mine")+"/5",15,pink)
            people.chunked(3).forEach{line->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    line.forEach{p->
                        Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
                            Face(p.str("portrait"),p.str("name"),30)
                            Box(Modifier.weight(1f)){Short(p.str("name"),13,muted)}
                            if(p.str("stars").isNotBlank())Short("★ "+p.str("stars"),13,pink)
                        }
                    }
                }
            }
        }
    }
}
