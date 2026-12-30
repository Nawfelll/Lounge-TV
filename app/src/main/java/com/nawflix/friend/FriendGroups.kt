package com.nawflix.friend

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun FriendGroups(info:JsonObject,client:FriendClient,revision:Long,room:String,watch:OpenParty) {
    var page by remember{mutableStateOf("all")}
    var mode by remember{mutableStateOf("films")}
    val scroll=LocalLoungeScroll.current
    LaunchedEffect(page,mode){scroll?.scrollTo(0)}
    var initial by remember{mutableStateOf<Pick?>(null)}
    var data by remember(page){mutableStateOf<JsonObject?>(null)}
    var error by remember{mutableStateOf("")}
    var notice by remember{mutableStateOf("")}
    var revisionLocal by remember{mutableStateOf(0)}
    var busy by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf("")}
    var proposed by remember{mutableStateOf(Pick(""))}
    var editing by remember{mutableStateOf(false)}
    var decorating by remember(page){mutableStateOf<Int?>(null)}
    var design by remember(page){mutableStateOf(RoomDesign())}
    var voting by remember(page){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val contacts=info.rows("contacts").filter{it.str("kind")=="friend"}
    LaunchedEffect(notice){if(notice.isNotBlank()){delay(9000);notice=""}}
    fun go(next:String,open:String="films"){
        mode=open;page=next;proposed=Pick("");editing=false;confirm="";initial=null;error=""
    }
    androidx.activity.compose.BackHandler(enabled=page!="all"){
        when{
            confirm.isNotEmpty()->confirm=""
            decorating!=null->decorating=null
            editing->editing=false
            mode=="invite"->mode="members"
            mode!="films"->{mode="films";initial=null}
            else->go("all")
        }
    }
    LaunchedEffect(page,revision,revisionLocal){
        if(page=="new")return@LaunchedEffect
        try{
            data=if(page=="all")client.call("f-groups")else client.call("f-group"){put("club",page)}
            error=""
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if((e as? FriendError)?.status in listOf(401,403,409,410))data=null
            error=if(data==null)(e as? FriendError)?.reason?:"Groupes indisponibles." else "Connexion interrompue. Nouvelle tentative automatique."
        }
    }
    var invitedNobody by remember{mutableStateOf(false)}
    fun act(action:String,club:String=page,body:JsonObjectBuilder.()->Unit={}){
        if(busy || voting)return
        busy=true
        notice=""
        scope.launch{
            try{
                val result=client.call("f-$action"){put("club",club);body()}
                when(action){
                    // Without an invited friend, the next step is sharing the code.
                    "new-group"->go(result.str("id"),if(invitedNobody)"members" else "films")
                    "ask-group"->if(result.str("status")=="waiting")
                        notice="Demande envoyée. Tu entreras dans « "+result.str("name")+" » dès que "+result.str("owner")+" aura accepté."
                        else go(result.str("id"))
                    "befriend"->notice=if(result.str("relation")=="friend")"Vous êtes maintenant amis." else "Demande d’ami envoyée."
                    "join-group"->go(club)
                    "leave-group","close-group"->go("all")
                    "invite-members"->mode="members"
                    "room-style"->if(page==club){
                        data=data?.let{design.applyTo(it)}
                        mode="films"
                    }
                    "wall-art"->decorating=null
                    "pick"->{proposed=Pick("");editing=false}
                }
                error="";confirm="";revisionLocal++
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=groupError(action,e)}
            finally{busy=false}
        }
    }
    if(page!="all"){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            TextAction("Tous mes groupes"){go("all")}
            Spacer(Modifier.weight(1f))
            if(data!=null)IconAction("Options du groupe",Icons.Outlined.MoreHoriz){
                confirm=if(confirm in listOf("options","exit"))"" else "options"
            }
        }
        if(data!=null && confirm in listOf("options","exit")){
            val owner=data?.flag("mine")==true
            val label=if(owner)"Supprimer le groupe" else "Quitter le groupe"
            if(confirm=="options" && owner){
                val enabled=data?.flag("tickets")==true
                Choice("Billets de cinéma",enabled,"Déchire ton billet avant la séance et garde la souche dans ton profil."){
                    act("ticket-mode"){put("on",!enabled)}
                }
            }
            if(confirm=="options")Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                QuietAction(label,if(owner)Icons.Outlined.DeleteOutline else Icons.Outlined.Logout){confirm="exit"}
            }else{
                Label(if(owner)"Supprimer « "+data?.str("name")+" » pour tout le monde ? Les propositions, votes et séances seront perdus." else "Quitter ce groupe et retirer tes propositions et votes ?",16,Color.White,true)
                Row(horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    Button("Annuler"){confirm=""}
                    TextAction(if(owner)"Confirmer la suppression" else "Confirmer le départ"){act(if(owner)"close-group" else "leave-group")}
                }
            }
        }
    }
    if(error!="")Label(error,15,pink)
    if(notice!="")Label(notice,15,Color.White)
    if(page=="new"){
        var group by remember{mutableStateOf("")}
        var style by remember{mutableStateOf("hd-tt0892769")}
        var selected by remember{mutableStateOf(setOf<String>())}
        val creating=page=="new"
        if(creating){
            Label("Nouveau groupe",24,Color.White,true)
            Entry(group,"Nom du groupe",40){group=it}
            Banner(style,group.ifBlank{"Ton groupe"},emptyList())
            CoverPicker(style){style=it}
        }else TextAction("Retour aux membres"){mode="members"}
        Label("Inviter des amis",18,Color.White,true)
        val invited=data?.rows("members").orEmpty().map{it.str("edge")}
        ContactSelector(contacts.filter{it.str("id") !in invited},selected){selected=it}
        if(creating && group.isBlank())Label("Donne un nom au groupe.",14,muted)
        else if(creating && selected.isEmpty())Label("Tu peux aussi le créer seul, puis partager son code.",14,muted)
        if(if(creating)group.isNotBlank() else selected.isNotEmpty())
            Button(if(creating)"Créer le groupe" else "Envoyer les invitations",accent=true){
                invitedNobody=selected.isEmpty()
                act(if(creating)"new-group" else "invite-members"){
                    if(creating){put("name",group.trim());put("banner",style)}
                    put("ids",JsonArray(selected.map{JsonPrimitive(it)}))
                }
            }
        return
    }
    val value=data?:run{
        if(error.isBlank())PendingScene() else QuietAction("Réessayer",Icons.Outlined.Refresh){revisionLocal++}
        return
    }
    if(page=="all"){
        val groups=value.rows("groups")
        if(groups.isEmpty()){
            Feature("office34","Ton premier groupe","Gardez une liste de films en commun, votez pour vos préférés et programmez vos séances.") {
                Button("Nouveau groupe",accent=true,icon=Icons.Outlined.GroupAdd){go("new")}
            }
            AskedGroups(value.rows("asked")){act("drop-ask"){put("ask",it)}}
            JoinWithCode(busy){act("ask-group"){put("code",it)}}
            return
        }
        Section("Mes groupes"){
            Button("Nouveau groupe",accent=true,icon=Icons.Outlined.GroupAdd){go("new")}
        }
        val count=if(groups.size>1 && !LocalSmall.current)2 else 1
        groups.chunked(count).forEach{line->
          Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(15.dp)){
           line.forEach{g->
            val id=g.str("id")
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(g.flag("accepted")){
                var focused by remember{mutableStateOf(false)}
                val src=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
                val hover by src.collectIsHoveredAsState()
                val shape=RoundedCornerShape(17.dp)
                Scene(g.str("banner"),188,Modifier.onFocusChanged{focused=it.isFocused}.clip(shape)
                    .border(2.dp,if(focused)pink else if(hover)pale else Color.Transparent,shape)
                    .clickable(interactionSource=src,indication=null){go(id)},compact=true){
                    Label(g.str("name"),23,Color.White,true)
                    val n=g.str("total")
                    Label(if(n=="1")"1 membre" else "$n membres",15,pale)
                    val asks=g.str("asks").toIntOrNull()?:0
                    if(asks>0)Short(if(asks==1)"1 demande à traiter" else "$asks demandes à traiter",14,pink)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Short("Ouvrir",14,pink)
                        Glyph(Icons.Outlined.ChevronRight,18,pink)
                    }
                }
            }else{
                Label(g.str("owner")+" t’invite dans « "+g.str("name")+" »",18,Color.White,true)
                Label("Les membres verront ton pseudo, ton portrait et tes propositions.",14)
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Button("Rejoindre",accent=true){act("join-group",id)}
                    TextAction("Décliner"){act("leave-group",id)}
                }
            }
            }
           }
           if(line.size<count)Spacer(Modifier.weight(1f))
          }
        }
        AskedGroups(value.rows("asked")){act("drop-ask"){put("ask",it)}}
        JoinWithCode(busy){act("ask-group"){put("code",it)}}
        return
    }
    val mine=value.flag("mine")
    val members=value.rows("members")
    val count=members.count{it.flag("accepted")}
    val together=count>=2
    val canVote=count>=3
    val tabs=linkedMapOf("films" to "Films à voir")
    if(canVote)tabs["top"]="Classement"
    if(together)tabs["draw"]=if(canVote)"Tirage" else "Départager"
    val requests=if(mine)value.rows("requests") else emptyList()
    tabs["members"]=if(requests.isEmpty())"Membres" else "Membres ("+requests.size+")"
    LaunchedEffect(count){
        if(!together && mode in listOf("top","calendar","draw","awards"))mode="films"
        if(together && !canVote && mode=="top")mode="draw"
    }
    if(together)tabs["calendar"]="Séances"
    if(together)tabs["awards"]="Awards"
    fun vote(item:JsonObject){
        val id=item.str("id")
        if(voting || busy || !canVote || item.flag("mine"))return
        voting=true
        scope.launch{
            try{
                client.call("f-heart"){put("club",value.str("id"));put("pick",id);put("on",!item.flag("chosen"))}
                if(page==value.str("id")){
                    error=""
                    val current=data?:value
                    val updated=current.rows("items").map{row->
                        if(row.str("id")!=id)row else {
                            val chosen=!item.flag("chosen")
                            val count=(item.str("votes").toIntOrNull()?:0)+(if(chosen)1 else -1)
                            JsonObject(row+mapOf("chosen" to JsonPrimitive(chosen),"votes" to JsonPrimitive(count.coerceAtLeast(0))))
                        }
                    }
                    data=JsonObject(current+("items" to JsonArray(updated)))
                    revisionLocal++
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error="Vote non confirmé. Actualise le groupe.";revisionLocal++}
            finally{voting=false}
        }
    }
    if(mine)tabs["studio"]="Décorer"
    val studio=mine && mode=="studio"
    val preview=if(studio)design.applyTo(value,preview=true) else value
    val stage:@Composable ColumnScope.()->Unit=stage@{
    if(mode=="films" || studio){
        RoomScreen(preview,::vote,{if(!busy)decorating=it},if(studio)({key->if(!busy)design=design.cycle(key)}) else null)
    }
    if(mine && decorating!=null){
        val side=decorating?:return@stage
        WallGallery(side,preview.str(if(side==0)"leftArt" else "rightArt"),{decorating=null}){imdb->
            if(studio){
                design=if(side==0)design.copy(leftArt=imdb) else design.copy(rightArt=imdb)
                decorating=null
            }else act("wall-art"){put("side",if(side==0)"left" else "right");put("imdb",imdb)}
        }
        return@stage
    }
    if(studio){
        RoomSettings(design,busy,{design=it},{mode="films"}){
            val chosen=design
            act("room-style"){chosen.writeTo(this)}
        }
        return@stage
    }
    if(mode=="draw" && together){
        GroupDraw(value,busy,error,{mode="films"},{title->initial=title;mode="calendar"}){pool->
            act("draw"){put("pool",JsonArray(pool.map{JsonPrimitive(it)}))}
        }
        return@stage
    }
    if(mode=="awards" && together){
        Awards(client,value,revision)
        return@stage
    }
    if(mode=="calendar" && together){
        Agenda(info,client,revision,room,watch,value,initial)
        return@stage
    }
    if(mode=="members" || mode=="invite"){
        Auditorium(members)
        if(mode=="invite" && mine){
            TextAction("Retour aux membres"){mode="members"}
            var selected by remember{mutableStateOf(setOf<String>())}
            val invited=members.map{it.str("edge")}
            ContactSelector(contacts.filter{it.str("id") !in invited},selected){selected=it}
            if(selected.isNotEmpty())Button("Envoyer les invitations",accent=true){
                act("invite-members"){put("ids",JsonArray(selected.map{JsonPrimitive(it)}))}
            }
            return@stage
        }
        GroupRequests(requests,{act("grant-ask"){put("ask",it)}}){act("drop-ask"){put("ask",it)}}
        members.forEach{m->
            Row(Modifier.fillMaxWidth().background(surface,field).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Face(m.str("portrait"),m.str("name"),38)
                Box(Modifier.weight(1f)){Short(m.str("name"))}
                if(!m.flag("accepted"))Short("Invitation envoyée",14,muted)
                MemberFriendship(m){act("befriend"){put("member",it)}}
                if(mine && !m.flag("self")){
                    val edge=m.str("edge")
                    val ref=m.str("ref")
                    val chosen=ref.ifBlank{edge}
                    if(confirm==chosen){
                        TextAction("Annuler"){confirm=""}
                        Button("Confirmer le retrait"){act("remove-seat"){if(ref.isBlank())put("edge",edge) else put("member",ref)}}
                    }else TextAction("Retirer"){confirm=chosen}
                }
            }
        }
        if(mine)Button("Inviter d’autres amis",accent=true){mode="invite"}
        GroupCodeCard(value.str("code"),mine){on->act("group-code"){put("on",on)}}
    }else{
        val ranked=mode=="top"
        if(!ranked){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    FavoriteEntry(-1,proposed,editing,{proposed=Pick(it);editing=true},{proposed=it;editing=false},"",{})
                    if(!editing && proposed.title.isNotBlank() && proposed.id.isBlank())CategoryChoice(proposed){proposed=it}
                }
                if(proposed.title.isNotBlank())Button("Proposer",accent=true){
                    val candidate=proposed
                    act("pick"){put("title",candidate.title.trim());put("kind",candidate.category);if(candidate.id.isNotBlank())put("imdb",candidate.id)}
                }
            }
        }
        val items=value.rows("items").filter{!ranked || it.str("votes")!="0"}
        if(ranked && items.isEmpty())Label("Votez dans Films à voir pour lancer le classement.")
        if(!ranked && items.isEmpty())Label("Propose un titre pour commencer.",15)
        items.forEachIndexed{i,p->
            val pick=p.str("id")
            val votes=p.str("votes")
            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                if(ranked)Short((i+1).toString(),22,pink)
                Box(if(canVote && !p.flag("mine"))Modifier.clickable(onClickLabel="Voter pour "+p.str("title")){vote(p)} else Modifier){
                    TitleArt(p.str("title"),p.str("imdb"))
                }
                Column(Modifier.weight(1f)){
                    Short(p.str("title"),18)
                    Short(p.str("author"),14,muted,false)
                }
                if(canVote)Short(if(votes=="1")"1 vote" else "$votes votes",14,muted)
                val chosen=p.flag("chosen")
                if(canVote && !p.flag("mine"))Button(if(chosen)"Retirer mon vote" else "Voter",accent=chosen){vote(p)}
                if(together)IconAction("Séance pour "+p.str("title"),Icons.Outlined.CalendarToday){initial=p.asPick();mode="calendar"}
                if(!ranked && (mine || p.flag("mine")))TextAction(if(confirm==pick)"Confirmer" else "Retirer"){
                    if(confirm==pick)act("drop-pick"){put("pick",pick)} else confirm=pick
                }
            }
        }
    }
    }
    GroupRoom(preview,tabs,if(mode=="invite")"members" else mode,content=stage){
        if(!busy && !voting){
            if(it=="studio" && !studio)design=RoomDesign.from(value)
            mode=it;confirm="";initial=null;decorating=null
        }
    }
}

