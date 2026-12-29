package com.nawflix.friend

import com.nuvio.tv.core.party.PartyRepository
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun ratingWindow(credits:Boolean?,position:Long,duration:Long):Boolean =
    credits ?: (duration>=30000L && position in (duration-minOf(120000L,duration/20)) until duration)

internal fun completedPlayback(ended:Boolean,position:Long,duration:Long) =
    (duration<=0 && ended) || (duration>=30000L && (ended || position>=duration*0.9))

internal fun watchTitle(title:String,season:Int?,episode:Int?):String {
    val safe=sharingTitle(title)
    if(safe.isBlank()) return ""
    val suffix = if (episode!=null) " · S${season?:1} E$episode" else ""
    return safe.take(96-suffix.length).dropLastWhile {it.isHighSurrogate()}+suffix
}

private class Viewing(val caption:String, val account:String, val id:String=deviceKey().take(32)) {
    val clock=PlayClock()
    var imdb:String?=null
    var genre:String?=null
    var director:String?=null
    var lastSent=-1L
    var completed=false
    var started=false
    var recorded=false
    var prompted=false
}
private class WatchSession(val repo:PartyRepository,val owner:()->String?,val load:(String)->String?) {
    fun access(account:String):FriendAccess? =
        if(owner()==account) FriendAccess.read(load(friendStore(account))) else null
}
private class Prompt(val viewing:Viewing,val service:WatchSession,val key:String,val recorded:Boolean)
@Volatile private var active:WatchSession? = null

internal fun currentSocialClient():FriendClient? {
    val host=active ?: return null
    val owner=host.owner() ?: return null
    val key=host.access(owner)?.token ?: return null
    return FriendClient(friendDomain,key,{active===host && host.access(owner)?.token==key},host.repo)
}
private val nextRating=MutableStateFlow<Prompt?>(null)
private val logScope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
private val failedWrite=MutableStateFlow(false)

private suspend fun Prompt.finish(stars:Int?=null) {
    val check={active===service && service.access(viewing.account)?.token==key}
    if(!check()) throw FriendError("Profil déconnecté.")
    FriendClient(friendDomain,key,check,service.repo).call("f-finish"){
        put("id",viewing.id)
        put("caption",viewing.caption)
        if(recorded){
            put("seconds",(viewing.clock.elapsedMs/1000L).coerceIn(0L,86400L))
            viewing.imdb?.let{put("imdb",it)}
            viewing.genre?.let{put("genre",it)}
            viewing.director?.let{put("director",it)}
        }
        if(stars!=null)put("stars",stars)
    }
}

@Composable
internal fun TrackViewing(title:String,season:Int?,episode:Int?,position:Long,duration:Long,
                          playing:Boolean,ended:Boolean,enabled:Boolean,movie:Boolean,promptAllowed:Boolean,genre:String?=null,director:String?=null,credits:Boolean?=null,mediaId:String=""){
    val service=active ?: return
    val owner=service.owner() ?: return
    val caption=remember(title,season,episode){ watchTitle(title,season,episode) }
    if(!enabled || caption.isBlank())return
    val viewing=remember(owner,caption,service,mediaId){
        Viewing(caption,owner).apply{imdb=mediaId.takeIf{it.matches(Regex("tt[0-9]{5,12}"))}}
    }
    val window=movie && promptAllowed && !ended && ratingWindow(credits,position,duration)
    fun clearRating(){
        val item=nextRating.value
        if(item?.viewing===viewing)nextRating.compareAndSet(item,null)
    }
    SideEffect{
        viewing.clock.sample(System.nanoTime()/1000000L,position,playing)
        fun clean(value:String?)=value?.let{sharingTitle(it).take(64).dropLastWhile{c->c.isHighSurrogate()}.ifBlank{null}}
        viewing.genre=clean(genre)
        viewing.director=clean(director)
    }
    fun handle(final:Boolean) {
        if(!viewing.completed || service!==active)return
        val access=service.access(owner) ?: return
        val event=Prompt(viewing,service,access.token,access.recording)
        if(access.recording && (!viewing.recorded || (final && viewing.lastSent!=viewing.clock.elapsedMs/1000L))){
            viewing.lastSent=viewing.clock.elapsedMs/1000L
            viewing.recorded=true
            logScope.launch {
                try {event.finish()}
                catch (e:CancellationException){throw e}
                catch (_:Exception){if(active===service && service.owner()==owner)failedWrite.value=true}
            }
        }
    }
    LaunchedEffect(viewing,playing,ended,window,completedPlayback(ended,position,duration)){
        if(playing)viewing.started=true
        if(viewing.started && (completedPlayback(ended,position,duration) || (window && credits==true))){
            viewing.completed=true
            handle(ended)
        }
        if(!window){clearRating();return@LaunchedEffect}
        if(!playing || !viewing.started || viewing.prompted)return@LaunchedEffect
        val access=service.access(owner) ?: return@LaunchedEffect
        if(access.ask && service===active){
            viewing.prompted=true
            nextRating.value=Prompt(viewing,service,access.token,access.recording)
        }
    }
    DisposableEffect(viewing){ onDispose{clearRating();handle(true)} }
}

@Composable
internal fun HistoryHost(repo:PartyRepository,owner:()->String?,load:(String)->String?){
    val host=remember(repo){WatchSession(repo,owner,load)}
    DisposableEffect(host){
        active=host
        onDispose { if(active===host){active=null;nextRating.value=null;failedWrite.value=false} }
    }
    val prompt by nextRating.collectAsState()
    val item=prompt ?: return
    if(item.service!==host)return
    var busy by remember(item){mutableStateOf(false)}
    var error by remember(item){mutableStateOf("")}
    var rating by remember(item){mutableStateOf(0)}
    var sent by remember(item){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val first=remember(item){FocusRequester()}
    fun close(){nextRating.compareAndSet(item,null)}
    LaunchedEffect(item){
        while(isActive) {
            delay(700)
            FriendPresence.awaitForeground()
            val token=withContext(Dispatchers.IO){host.access(item.viewing.account)?.token}
            if(host.owner()!=item.viewing.account || token!=item.key){close();break}
        }
    }
    Dialog(onDismissRequest={if(!busy)close()}){
        Column(Modifier.widthIn(max=480.dp).fillMaxWidth().background(night,RoundedCornerShape(24.dp))
            .friendGlass(24).padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Label("Ta note",25,Color.White,true)
            Label(item.viewing.caption,18,pink,true)
            Label(if(item.recorded) "Ta note rejoint ton historique Lounge." else "Noter ce film l’ajoute à ton historique Lounge.",14)
            Label("Les amis le verront si tu as activé le partage de l’historique.",13)
            if(sent){
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Label("Note enregistrée   ★  $rating/5",16,pink)
                    Button("Changer"){sent=false}
                }
                Column(Modifier.heightIn(max=209.dp).verticalScroll(rememberScrollState())) {
                    Ranking(FriendClient(friendDomain,item.key,{host.owner()==item.viewing.account},host.repo),false,0L,item.viewing.caption)
                }
            } else RatingStars(rating){ value ->
                if(!busy) {
                    busy=true;rating=value
                    scope.launch {
                        try{item.finish(value);sent=true}
                        catch(e:CancellationException){throw e}
                        catch(_:Exception){error="Note non enregistrée. Réessaie."}
                        finally{busy=false}
                    }
                }
            }
            if(error.isNotBlank())Label(error,14,pink)
            // OK pressed for the film a second too late must not give it one star.
            Button(if(sent)"Fermer" else "Passer",Modifier.focusRequester(first)){if(!busy)close()}
            LaunchedEffect(item,sent){withFrameNanos{};runCatching{first.requestFocus()}}
        }
    }
}

@Composable
internal fun RatingStars(stars:Int,first:FocusRequester?=null,rate:(Int)->Unit) {
    var preview by remember { mutableStateOf(0) }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        (1..5).forEach { n->
            var focused by remember{mutableStateOf(false)}
            val interaction=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
            val hovered by interaction.collectIsHoveredAsState()
            LaunchedEffect(hovered,focused){if(hovered||focused)preview=n else if(preview==n)preview=0}
            Box(Modifier.size(42.dp).then(if(n==1 && first!=null)Modifier.focusRequester(first) else Modifier)
                .onFocusChanged{focused=it.isFocused}.semantics{contentDescription="Note $n sur 5"}
                .background(if(focused || hovered)pink.copy(.18f) else Color.White.copy(.045f),CircleShape)
                .border(1.dp,if(focused)pink else Color.Transparent,CircleShape)
                .clickable(interactionSource=interaction,indication=null){rate(n)},contentAlignment=Alignment.Center) {
                Label("★",25,if(n<=(if(preview>0)preview else stars)) pink else muted.copy(.52f))
            }
        }
    }
}

@Composable
internal fun HistoryPanel(client:FriendClient,scope:String,friendId:String="",version:Long) {
    val mine=scope=="mine"
    val io=rememberCoroutineScope()
    var page by remember { mutableStateOf<JsonObject?>(null) }
    var cursor by remember {mutableStateOf<List<JsonObject>>(emptyList())}
    var revision by remember{mutableStateOf(0)}
    var busy by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var clear by remember{mutableStateOf(false)}
    val formatter=remember{SimpleDateFormat("d MMM yyyy 'à' HH:mm",Locale.FRANCE)}
    val failed by failedWrite.collectAsState()
    if(failed && mine) TextAction("Une lecture n’a pas pu être enregistrée. Fermer"){failedWrite.value=false}
    fun change(action:String,id:String="",stars:Int?=null){
        if(busy)return
        busy=true
        io.launch{
            try{
                client.call("f-$action"){
                    put("id",id)
                    if(action=="rate")put("stars",stars?.let(::JsonPrimitive)?:JsonNull)
                    if(action=="clear-history")put("confirm",true)
                }
                clear=false;selected="";revision++
                if(action!="rate")cursor=emptyList()
            }catch(e:CancellationException){throw e}
            catch(_:Exception){error="Changement non enregistré. Réessaie."}
            finally{busy=false}
        }
    }
    LaunchedEffect(cursor,revision,version,scope,friendId){
        try {
            page=client.call("f-history"){
                put("scope",scope);put("id",friendId)
                cursor.lastOrNull()?.let { put("before",it) }
            }
            error=""
        }catch(e:CancellationException){throw e}
        catch(_:Exception){page=null;error="Historique indisponible."}
    }
    if(error!=""){Label(error,14,pink);TextAction("Réessayer"){revision++}}
    val rows=page?.rows("entries")
    if(rows==null){if(error=="")PendingScene();return}
    if(rows.isEmpty()){
        when(scope){
            "mine"->Feature("interstellar","Mon historique",
                if(LocalRecord.current)"Tes films et épisodes terminés apparaîtront ici. Tu pourras les noter ou modifier une note."
                else "Tu peux noter un film à la fin de la séance ou enregistrer automatiquement tes lectures sur cet appareil."){
                    if(!LocalRecord.current)Button("Régler l’historique",accent=true,click=LocalHistorySettings.current)
                }
            "friend"->Label("Aucune séance partagée pour le moment.")
            else->Feature("shows","Le journal de tes amis","Retrouve ici les films, épisodes et notes que tes amis choisissent de partager."){
                if(!LocalHasFriends.current)OpenInvite()
            }
        }
    }else if(scope=="feed"){
        Section("Dernières séances")
        if(rows.any{it.flag("hidden")})Label("Note un film dans ton historique pour découvrir les notes de tes amis.",14)
    }else if(mine)Section("Mon historique")
    rows.forEach { row->
        val id=row.str("id")
        val note=row.str("stars").toIntOrNull()?:0
        key(id) {
            Row(Modifier.fillMaxWidth().background(surface,field).padding(14.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                TitleArt(row.str("caption"),size=52)
                Column(Modifier.weight(1f)){
                    if(!mine)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        Face(row.str("avatar"),row.str("name"),23)
                        Short(row.str("name"),14,pink)
                    }
                    Label(row.str("caption"),17,Color.White,true)
                    val date=formatter.format(Date(row.str("viewed").toLong()))
                    Short(date,13,muted,false)
                }
                if(note>0) Short("★  $note/5",16,pink)
                if(row.flag("hidden"))Short("Note surprise",13,pink)
                if(mine) TextAction(if(selected==id)"Fermer" else if(note==0)"Noter" else "Modifier"){
                    selected=if(selected==id)"" else id
                }
            }
            if(mine && selected==id) {
                RatingStars(note){change("rate",id,it)}
                if(note>0)Ranking(client,false,version+revision,row.str("caption"))
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    if(note>0)TextAction("Retirer ma note"){change("rate",id)}
                    TextAction("Retirer de l’historique"){change("hide",id)}
                }
            }
        }
    }
    if(cursor.isNotEmpty() || page?.flag("more")==true) Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if(cursor.isNotEmpty())Button("Plus récents"){page=null;cursor=cursor.dropLast(1);selected=""}
        if(page?.flag("more")==true && rows.isNotEmpty())Button("Plus anciens"){
            val end=rows.last()
            cursor=cursor+buildJsonObject{put("id",end.str("id"));put("at",end.str("viewed").toLong())}
            page=null;selected=""
        }
    }
    if(mine && rows.isNotEmpty()){
        if(clear){
            Label("Effacer tous tes films, épisodes et notes sur Lounge ?",14,pink)
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Button("Annuler"){clear=false}
                Button("Confirmer l’effacement"){change("clear-history")}
            }
        } else TextAction("Effacer mon historique"){clear=true}
    }
}



// Appear on the home screen only for a confirmed or tentative booking.
internal val reminderShown=MutableStateFlow(true)
@Composable
internal fun FriendReminder(){
    var next by remember{mutableStateOf<JsonObject?>(null)}
    LaunchedEffect(Unit){
        var previous:String?=null
        var fetched=0L
        while(isActive){
            FriendPresence.awaitForeground()
            val svc=active
            val owner=svc?.owner?.invoke()
            val now=System.currentTimeMillis()
            if(owner!=previous){next=null;fetched=0;previous=owner}
            if(svc!=null && owner!=null && FriendPresence.foreground.value && now-fetched !in 0L..180000L){
                val access=withContext(Dispatchers.IO){svc.access(owner)}
                if(access==null){next=null;fetched=now-165000}
                else{
                    try{
                        next=FriendClient(friendDomain,access.token,{svc===active && svc.owner()==owner},svc.repo)
                            .call("f-next").rows("events").firstOrNull()
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){next=null}
                    fetched=now
                }
            }
            delay(1500)
        }
    }
    val shown by reminderShown.collectAsState()
    if(shown)next?.let{e->
        Column(Modifier.widthIn(max=300.dp).background(Color(0xE51A141E),RoundedCornerShape(14.dp)).padding(horizontal=16.dp,vertical=11.dp)){
            Short("Lounge   "+localDate(e.str("starts").toLong(),"EEE d MMM 'à' HH:mm"),13,pink)
            Short(e.str("film"),16)
        }
    }
}

internal class PlayClock {
    private var lastTime=0L
    private var lastPosition=0L
    private var running=false
    var elapsedMs=0L
        private set
    fun sample(time:Long,position:Long,playing:Boolean){
        val delta=time-lastTime
        val advance=position-lastPosition
        if(playing && running && advance==0L && delta in 0L..1250L)return
        if(running && delta in 1..5000L && advance in 1..(delta*4+1000L))
            elapsedMs+=delta
        lastTime=time
        lastPosition=position
        running=playing
    }
}
