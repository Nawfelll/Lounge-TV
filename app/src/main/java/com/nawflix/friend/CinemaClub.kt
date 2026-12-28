package com.nawflix.friend

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.components.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

private val prizes=linkedMapOf("film" to "Meilleur film","laugh" to "Meilleur fou rire","fan" to "Cinéphile de l’année","advice" to "Pire recommandation")
internal fun prizeWinners(rows:List<JsonObject>,category:String):List<String>{
    val ballots=rows.filter{it.str("category")==category}
    val high=ballots.maxOfOrNull{it.str("score").toIntOrNull()?:0}?:return emptyList()
    return ballots.filter{it.str("score").toIntOrNull()==high}.map{it.str("nominee")}
}

@Composable
internal fun Awards(client:FriendClient,team:JsonObject,revision:Long){
    val now=java.time.Year.now(java.time.ZoneOffset.UTC).value
    val club=team.str("id")
    var year by remember(club){mutableStateOf(now)}
    var data by remember(club,year){mutableStateOf<JsonObject?>(null)}
    var index by remember(club,year){mutableStateOf(0)}
    var message by remember(year){mutableStateOf("")}
    var confirm by remember(year){mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var cycle by remember{mutableStateOf(0)}
    val scope=rememberCoroutineScope()
    val key=prizes.keys.elementAt(index)
    val revealed=data?.flag("revealed")==true
    val votes=data?.rows("results").orEmpty()
    val selected=votes.find{it.str("category")==key}?.str("nominee").orEmpty()
    var draft by remember(key,selected,year){mutableStateOf(selected)}
    suspend fun fetch(action:String,nominee:String=""){
        try{
            data=client.call("f-"+action){
                put("club",club);put("year",year)
                if(action=="ballot"){put("category",key);put("nominee",nominee)}
            }
            if(action=="reveal")index=0
            message=if(action=="ballot")"Vote enregistré" else ""
        }catch(e:CancellationException){throw e}
        catch(e:Exception){message=if(action=="reveal" && (e as? FriendError)?.status in 400..499)"Il faut au moins deux votes pour ouvrir le résultat." else "Impossible d’actualiser. Réessaie."}
    }
    fun act(action:String,nominee:String=""){
        if(busy)return
        busy=true
        scope.launch{try{fetch(action,nominee)}finally{busy=false;confirm=false;cycle++}}
    }
    LaunchedEffect(year,revision,cycle,busy){if(!busy)fetch("awards")}
    val gold=Color(0xFFFFDA9B)
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff4c2032),Color(0xff1a1018))),RoundedCornerShape(18.dp)).padding(16.dp),
        verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Label("Lounge Awards",28,gold,true)
            Label(team.str("name")+"   /   "+year,15,pale)
            if(data?.flag("open")==true)Label(if(revealed)"Palmarès" else if(data?.str("total")=="1")"1 votant · votes secrets" else data?.str("total")+" votants · votes secrets",14,gold)
        }
        key(year,index,revealed){
            val t by mokaClock(1580)
            Box(Modifier.size(if(LocalSmall.current)104.dp else 150.dp)){
                Canvas(Modifier.fillMaxSize()){
                    val w=size.width
                    val h=size.height
                    val u=stepAt(t,0f,.92f)
                    for(side in listOf(-1f,1f)){
                        val a=w*(.5f+.54f*side)
                        val x=w*(.5f+side*(1-u)*.58f)
                        val cone=Path().apply{moveTo(a,0f);lineTo(x-w*.27f,h*.8f);lineTo(x+w*.27f,h*.8f);close()}
                        drawPath(cone,Brush.verticalGradient(listOf(Color.Transparent,gold.copy(alpha=.17f))))
                    }
                    drawOval(gold.copy(.15f),Offset(w*.2f,h*.74f),Size(w*.6f,h*.12f))
                }
                MokaFigure(t,MokaPose.GALA,Modifier.fillMaxSize())
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())){
        for(y in now downTo maxOf(2026,now-5))QuietAction(y.toString(),active=y==year){if(!busy)year=y}
        QuietAction("Actualiser",Icons.Outlined.Refresh){cycle++}
    }
    if(message.isNotBlank())Label(message,15,pink)
    val info=data?:return
    if (!info.flag("open")){
        Label("Quatre prix à décerner ensemble. Chacun vote en privé. Le propriétaire du salon ouvre les enveloppes.",16,pale)
        if(team.flag("mine")&&year>=now-1)Button("Ouvrir les votes",accent=true){act("awards-open")}
        else Label("Aucune cérémonie ouverte pour cette année.")
        return
    }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        prizes.keys.forEachIndexed{i,c->
            QuietAction(if(revealed)"Prix "+(i+1) else "Prix "+(i+1)+(if(votes.any{it.str("category")==c})" ✓" else ""),active=index==i){
                if(!busy){index=i;confirm=false}
            }
        }
    }
    Label(prizes.getValue(key),22,Color.White,true)
    if(revealed){
        val winners=prizeWinners(votes,key)
        key(index){
            val t by mokaClock(1240)
            Box(Modifier.fillMaxWidth().graphicsLayer{alpha=stepAt(t,.3f,1f);translationY=(1-alpha)*18f}){
                Label(winners.joinToString("   •   ").ifBlank{"Prix non attribué"},28,gold,true)
            }
        }
        if(winners.size>1)Label("Ex æquo")
        Button(if(index<3)"Ouvrir l’enveloppe suivante" else "Revoir le palmarès",accent=true){index=(index+1)%4}
        return
    }
    val member=key=="fan"||key=="advice"
    if(!member)Entry(draft,"Titre du film",100){draft=it}
    val candidates=info.rows(if(member)"people" else "films")
    candidates.forEach{item->
        val title=item.str("label")
        QuietAction(title,if(draft==title)Icons.Outlined.Check else null,active=title==draft){draft=title}
    }
    if(selected.isNotBlank())Label("Ton vote · "+selected,15,pink)
    if(draft.isNotBlank()&&draft.trim()!=selected)Button("Enregistrer mon vote",accent=true){act("ballot",draft.trim())}
    if(team.flag("mine") && (info.str("total").toIntOrNull()?:0)>=2){
        Rule()
        if(confirm){
            Label("La cérémonie clôture définitivement les quatre votes de cette année.")
            Button("Clôturer et révéler"){act("reveal")}
            QuietAction("Annuler"){confirm=false}
        }else QuietAction("Lancer la cérémonie",Icons.Outlined.EmojiEvents){confirm=true}
    }
}

@Composable
internal fun TicketAlbum(client:FriendClient){
    var before by remember{mutableStateOf<Long?>(null)}
    var stubs by remember{mutableStateOf(emptyList<JsonObject>())}
    var more by remember{mutableStateOf(false)}
    var retry by remember{mutableStateOf(0)}
    var failed by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    LaunchedEffect(before,retry){
        loading=true;failed=false
        try{
            val rows=client.call("f-album"){before?.let{put("before",it)}}.rows("tickets")
            more=rows.size==25
            stubs=stubs+rows
        }catch(e:CancellationException){throw e}
        catch(e:Exception){failed=true}
        finally{loading=false}
    }
    if(stubs.isEmpty()&&!failed&&!loading)Label("Tes billets déchirés apparaîtront ici. Le propriétaire du salon peut les activer dans les options du groupe.")
    stubs.forEach{e->
        key(e.str("id"),e.str("starts")){
            var show by remember{mutableStateOf(false)}
            Row(Modifier.fillMaxWidth().background(surface,field).clickable{show=!show}.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Label(e.str("film"),19,pale,true)
                    Label(e.str("team")+"  ·  "+eventTime(e),14)
                }
                Short("Place "+e.str("seat"),15,pink)
            }
            if(show)Ticket(e)
        }
    }
    if (failed)QuietAction("Réessayer"){retry++}
    else if(loading)Label("Ouverture de l’album…")
    else if(more)QuietAction("Billets précédents"){before=stubs.last().str("torn").toLongOrNull()}
}

@Composable
internal fun Admission(event:JsonObject,busy:Boolean,tear:()->Unit){
    val saved=event.str("torn").isNotEmpty()
    val alreadySaved=remember(event.str("id"),event.str("starts")){saved}
    val snapped=saved&&!alreadySaved
    val settle=key(snapped){mokaClock(820).value}
    val seat=event.str("torn").ifBlank{event.str("seat")}
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(0xff271d23)).padding(horizontal=14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        key(saved){
            val tension=if(snapped)stepAt(settle,0f,.11f)-stepAt(settle,.11f,.56f) else 0f
            Box(Modifier.graphicsLayer{translationX=-14*tension;rotationZ=-17*tension}){
                MokaMoment(if(saved)MokaPose.OK else MokaPose.TICKET,100)
            }
        }
        Column(Modifier.weight(1f)){
            Label("Place "+seat,18,pink,true)
            Label(when{saved->"Souche conservée dans ton profil"
                event.flag("admission")->"Choisis « Déchirer » pour entrer en salle."
                else->"Ouverture une heure avant la séance."},14,pale)
        }
        if((!saved&&event.flag("admission")) || (snapped && settle<.7f)){
            val validate by rememberUpdatedState(tear)
            val u=if(snapped)stepAt(settle,0f,.67f) else 0f
            Column(Modifier.width(114.dp).graphicsLayer{
                translationX=u*112;translationY=88*u*u;rotationZ=39*u;alpha=1-u
            }.clip(RoundedCornerShape(8.dp)).background(pink)
             .clickable(enabled=!busy&&!saved,onClickLabel="Déchirer le billet"){validate()}
             .drawWithContent{
                 drawContent()
                 val spacing=size.height/10
                 for(i in 0..10)drawCircle(Color(0xff271d23),spacing*.33f,Offset(0f,spacing*i))
             }.padding(9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Canvas(Modifier.fillMaxWidth().height(17.dp)){
                    val ink=Color(0xff341221)
                    var left=5f
                    val k=size.width/84f
                    val seed=event.str("id").hashCode()
                    var n=0
                    while(left<79){
                        val bar=if(seed ushr (n++%31) and 1==1)2.2f else .9f
                        drawLine(ink,Offset(k*left,0f),Offset(k*left,size.height),bar*k)
                        left+=bar+1.6f
                    }
                }
                Label(if(busy)"Validation…" else "Déchirer",14,Color.Black,true)
            }
        }
    }
}

@Composable
internal fun ArchiveReel(date:String){
    val t by mokaClock(2350)
    val putAway=stepAt(t,.42f,1.78f)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        MokaFigure(t,MokaPose.DRAW,Modifier.size(92.dp))
        Canvas(Modifier.width(110.dp).height(72.dp)){
            val r=size.height*.29f
            val c=Offset(r+(size.width-2*r)*putAway,size.height*.52f-r*kotlin.math.sin(putAway*3.14159f))
            rotate(putAway*200,c){
                drawCircle(pink,r,c)
                repeat(5){rotate(it*72f,c){drawCircle(Color(0xff362231),r*.19f,c+Offset(0f,r*.59f))}}
            }
            drawRoundRect(Color(0xff724858),Offset(size.width-2.25f*r,size.height*.55f),Size(r*2.25f,r),CornerRadius(5f))
        }
        Box(Modifier.weight(1f).graphicsLayer{alpha=stepAt(t,1.12f,2.1f)}.padding(9.dp)){Label(date,15,pink,true)}
    }
}
