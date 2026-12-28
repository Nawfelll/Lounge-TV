package com.nawflix.friend

import androidx.compose.foundation.*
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

import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween

internal typealias CardWriter=suspend (ImageBitmap,String)->String
internal val LocalCardWriter=staticCompositionLocalOf<CardWriter?> { null }

@Composable
internal fun SavedCard(name:String,label:String,content:@Composable ()->Unit){
    val save=LocalCardWriter.current ?: rememberCardWriter()
    val scope=rememberCoroutineScope()
    val layer=rememberGraphicsLayer()
    var progress by remember(name){mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    Box(Modifier.fillMaxWidth().drawWithContent{
        layer.record{this@drawWithContent.drawContent()}
        drawLayer(layer)
    }){
        content()
    }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Button(if(busy)"Enregistrement…" else label,accent=true){
            if(!busy){
                busy=true
                scope.launch{
                    progress=try{
                        val image=layer.toImageBitmap()
                        save(image,name)
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){"Enregistrement impossible sur cet appareil."}
                    finally{busy=false}
                }
            }
        }
        if(progress.isNotBlank())Box(Modifier.weight(1f)){Label(progress,14)}
    }
}

@Composable
internal fun Ticket(e:JsonObject){
    val number=e.str("id").take(8).uppercase()
    val id=e.str("imdb").ifBlank{featuredTitles.find{it.title.equals(e.str("film"),true)}?.id.orEmpty()}
    val poster=posterUrl(id)
    val seat=e.str("torn").ifBlank{e.str("seat")}
    val host=e.str("team").ifBlank{e.str("host")}
    val guests=e.rows("guests").filter{it.str("answer")=="yes"}.map{it.str("name")}
    var names by remember(number){mutableStateOf(false)}
    SavedCard("Billet-$number","Enregistrer le billet"){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFFFDBE6)).height(IntrinsicSize.Min)){
            Box(Modifier.width(172.dp).heightIn(min=255.dp).fillMaxHeight().background(Color(0xFF2D1C2A)),contentAlignment=Alignment.Center){
                Still("interstellar",Modifier.matchParentSize())
                Label("Lounge",26,pink,true)
                poster?.let{AsyncImage(model=it,contentDescription="Affiche de "+e.str("film"),contentScale=ContentScale.Crop,modifier=Modifier.matchParentSize())}
            }
            Column(Modifier.weight(1f).padding(horizontal=22.dp,vertical=18.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                val ink=Color(0xFF271621)
                val notes=Color(0xFF614250)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Short("Lounge",18,ink)
                    Short("N° $number",14,notes)
                }
                Spacer(Modifier.height(5.dp))
                Label(e.str("film"),27,ink,true)
                Label(eventTime(e),17,ink,true)
                Label("Séance de "+host,14,notes)
                Spacer(Modifier.height(3.dp))
                Canvas(Modifier.fillMaxWidth().height(2.dp)){
                    drawLine(notes.copy(.55f),androidx.compose.ui.geometry.Offset.Zero,
                        androidx.compose.ui.geometry.Offset(size.width,0f),1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(7f,7f)))
                }
                val participants=if(names && guests.isNotEmpty())guests.joinToString(", ") else when{
                    guests.isEmpty()->if(e.str("torn").isNotBlank())"Souche conservée" else "Invitation personnelle"
                    guests.size==1->"1 place confirmée"
                    else->guests.size.toString()+" places confirmées"
                }
                Label(if(seat.isBlank())participants else "Place $seat   ·   $participants",14,ink,true)
                Label("Heure locale  "+e.str("starts").toLongOrNull()?.let{localDate(it,"z")}.orEmpty(),12,notes)
            }
        }
    }
    if(guests.isNotEmpty())Choice("Inscrire les pseudos des présents sur le billet",names){names=!names}
}

internal data class Period(val start:Long,val end:Long,val label:String,val offset:Int)
internal fun rewindPeriod(yearly:Boolean,step:Int,base:Calendar=Calendar.getInstance()):Period{
    val c=base.clone() as Calendar
    c.set(Calendar.DAY_OF_MONTH,1)
    c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0)
    if(yearly)c.set(Calendar.MONTH,0)
    val field=if(yearly)Calendar.YEAR else Calendar.MONTH
    c.add(field,step)
    val start=c.timeInMillis
    val label=localDate(start,if(yearly)"yyyy" else "MMMM yyyy")
    c.add(field,1)
    return Period(start,c.timeInMillis,label,base.timeZone.getOffset(base.timeInMillis)/60000)
}

@Composable
internal fun Rewind(client:FriendClient,recording:Boolean){
    var yearly by remember{mutableStateOf(false)}
    var step by remember{mutableStateOf(0)}
    val period=remember(step,yearly){rewindPeriod(yearly,step)}
    var result by remember(period){mutableStateOf<JsonObject?>(null)}
    var error by remember(period){mutableStateOf(false)}
    var retry by remember{mutableStateOf(0)}
    LaunchedEffect(period,retry){
        try{
            result=client.call("f-rewind"){put("start",period.start);put("end",period.end);put("offset",period.offset)}
            error=false
        }catch(e:CancellationException){throw e}
        catch(_:Exception){error=true}
    }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        TextAction("Mois",!yearly){yearly=false;step=0}
        TextAction("Année",yearly){yearly=true;step=0}
        Spacer(Modifier.weight(1f))
        TextAction("Précédent"){step--}
        Short(period.label,17,pink)
        if(step<0)TextAction("Suivant"){step++}
    }
    if(error){TextAction("Réessayer"){retry++};return}
    val r=result?:run{PendingScene();return}
    if(r.str("total")=="0" && r.str("shared")=="0"){
        Feature("blade-runner","Ton Rewind",
            if(recording)"Les séances confirmées et les titres terminés pendant cette période composeront ton bilan."
            else "Enregistre tes lectures pour retrouver ton temps de visionnage, tes meilleures notes et tes habitudes de cinéma."){
                if(!recording)Button("Régler l’historique",accent=true,click=LocalHistorySettings.current)
            }
    }else{
        key(period){RewindStory(period,r)}
        if(!recording)TextAction("Gérer l’enregistrement des lectures",action=LocalHistorySettings.current)
        else Label("Durée mesurée sur les lectures terminées. Genres et réalisateurs selon les fiches disponibles.",14)
    }
}
@Composable
internal fun RewindStory(period:Period,r:JsonObject) {
    val seconds=r.str("seconds").toLongOrNull()?:0
    val duration=when{
        seconds>=3600->"%d h %02d".format(seconds/3600,seconds/60%60)
        seconds>=60->"%d min".format(seconds/60)
        else->""
    }
    val slides=buildList<Triple<String,String,String>>{
        val n=r.str("total").toIntOrNull()?:0
        val titles=if(n==1)"1 lecture dans ton historique" else "$n lectures dans ton historique"
        if(n>0)add(Triple("Ton temps cinéma",duration.ifBlank{n.toString()},if(duration.isBlank()){if(n==1)"lecture enregistrée" else "lectures enregistrées"} else titles))
        val top=r.rows("favorites")
        if(top.isNotEmpty())add(Triple("Tes meilleures notes",top.first().str("caption"),top.first().str("stars")+"/5"+top.drop(1).joinToString(""){"     "+it.str("caption")+"   "+it.str("stars")+"/5"}))
        if(r.str("genre")!="")add(Triple("Ton genre le plus fréquent",r.str("genre"),"D’après tes lectures enregistrées"))
        if(r.str("director")!="")add(Triple("À la réalisation",r.str("director"),"Le nom qui revient le plus souvent"))
        if(r.str("hour").isNotBlank())add(Triple("Ton heure de prédilection",r.str("hour")+" h","L’heure à laquelle tu termines le plus de séances"))
        if(r.str("buddy")!=""){
            val count=r.str("shared")
            add(Triple("Ton partenaire de cinéma",r.str("buddy"),if(count=="1")"1 séance confirmée ensemble" else "$count séances confirmées ensemble"))
        }
    }
    if(slides.isEmpty())return
    var index by remember{mutableStateOf(0)}
    val current=index.coerceAtMost(slides.lastIndex)
    val art=listOf("interstellar","arrakis","blade-runner")
    val library=LocalArtIds.current
    val films=remember(r,library){slides.mapIndexed{i,slide->rewindArtwork(r,slide.first,i,library)?.id}}
    SavedCard("Rewind-"+period.start+"-"+(current+1),"Enregistrer la carte"){
        Crossfade(current,animationSpec=tween(300),label="Carte Rewind"){i->
            val slide=slides[i]
            val id=art[i%art.size]
            val bg by produceState<ByteArray?>(null,id){
                value=withContext(Dispatchers.IO){FriendClient::class.java.getResourceAsStream("/friend/$id.webp")?.use{it.readBytes()}}
            }
            Box(Modifier.fillMaxWidth().heightIn(min=274.dp).clip(RoundedCornerShape(23.dp)).background(Color(0xFF241926))){
                bg?.let{AsyncImage(model=it,contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
                films[i]?.let{AsyncImage(model="https://images.metahub.space/background/medium/$it/img",contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xF6100D13),Color(0xAB1B131E),Color(0x44160E16)))))
                Column(Modifier.fillMaxWidth().padding(28.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Short("Lounge Rewind",19,pink)
                        Short(period.label,16)
                    }
                    Spacer(Modifier.height(32.dp))
                    Label(slide.first,17,Color.White,true)
                    Label(slide.second,if(slide.second.length>26)30 else 43,pink,true)
                    Label(slide.third,16,Color.White)
                }
            }
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
        if(current>0)TextAction("Carte précédente"){index--}
        Spacer(Modifier.weight(1f))
        Short("${current+1} sur ${slides.size}",14,muted)
        if(current<slides.lastIndex)Button("Carte suivante"){index++}
        else if(current>0)TextAction("Revoir"){index=0}
    }
}

// No history title is sent to search. Resolve legacy rows only against an unambiguous local match.
internal fun rewindArtwork(data:JsonObject,heading:String,index:Int,library:Map<String,String>):Pick? {
    fun resolve(row:JsonObject):Pick?{
        val title=row.str("caption").substringBefore(" · S").trim()
        if(title.isEmpty())return null
        val id=row.str("imdb").takeIf{posterUrl(it)!=null}
            ?:library[filmKey(title)]?.takeIf{posterUrl(it)!=null}
            ?:featuredTitles.singleOrNull{it.title.equals(title,true)||it.original.equals(title,true)}?.id
            ?:return null
        return Pick(title,id)
    }
    val best=data.rows("favorites")
    val rows=data.rows("visuals")
    when(heading){
        "Tes meilleures notes"->return best.firstOrNull()?.let(::resolve)
        "Ton genre le plus fréquent"->rows.filter{it.str("genre")==data.str("genre")}.firstNotNullOfOrNull(::resolve)?.let{return it}
        "À la réalisation"->rows.filter{it.str("director")==data.str("director")}.firstNotNullOfOrNull(::resolve)?.let{return it}
    }
    val known=(rows+best).mapNotNull(::resolve).distinctBy{it.id}
    return if(known.isEmpty())null else known[index%known.size]
}
