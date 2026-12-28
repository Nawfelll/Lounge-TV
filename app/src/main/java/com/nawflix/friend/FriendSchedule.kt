package com.nawflix.friend

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.*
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
import androidx.compose.ui.semantics.*
import java.time.*
import java.time.format.DateTimeFormatter
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

internal fun localDate(ms:Long,format:String)=SimpleDateFormat(format,Locale.FRANCE).format(Date(ms))
internal fun eventTime(e:JsonObject)=e.str("starts").toLongOrNull()?.let{localDate(it,"EEEE d MMMM yyyy 'à' HH'h'mm")} ?: "Horaire indisponible"
internal fun posterUrl(id:String):String?=id.takeIf{Regex("^tt[0-9]{6,12}$").matches(it)}
    ?.let{"https://images.metahub.space/poster/medium/$it/img"}

internal suspend fun findFilms(title:String,kind:String="movie"):List<JsonObject> = withContext(Dispatchers.IO){
    val term=URLEncoder.encode(title.trim(),"UTF-8").replace("+","%20")
    val c=URL("https://v3-cinemeta.strem.io/catalog/$kind/top/search=$term.json").openConnection() as HttpURLConnection
    try {
        c.connectTimeout=6000
        c.readTimeout=8000
        c.instanceFollowRedirects=false
        require(c.responseCode==200)
        val text=c.inputStream.bufferedReader().use { input->
            val result=StringBuilder()
            val buffer=CharArray(8192)
            while(true){
                val n=input.read(buffer)
                if(n<0)break
                require(result.length+n<=2500000)
                result.append(buffer,0,n)
            }
            result.toString()
        }
        Json.parseToJsonElement(text).jsonObject.rows("metas")
            .filter{posterUrl(it.str("id"))!=null && it.str("name").isNotBlank()}
    }finally{c.disconnect()}
}

@Composable
internal fun ContactSelector(contacts:List<JsonObject>,selected:Set<String>,choose:(Set<String>)->Unit){
    if(contacts.isEmpty())Label("Aucun autre ami à inviter pour le moment.")
    val across=if(!LocalSmall.current && contacts.size>1)2 else 1
    contacts.chunked(across).forEach{pair->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            pair.forEach { friend->
                val id=friend.str("id")
                val picked=id in selected
                Tile(Modifier.weight(1f),picked,{ choose(if(picked)selected-id else selected+id) }){
                    Face(friend.str("portrait"),friend.str("name"),40,friend.flag("online"))
                    Column(Modifier.weight(1f)){
                        Short(friend.str("name"),16)
                        if(friend.flag("available"))Short("Libre pour une séance",13,pink)
                    }
                    if(picked)Glyph(Icons.Outlined.CheckCircle,23,pink,"Sélectionné")
                    else Glyph(Icons.Outlined.RadioButtonUnchecked,22,muted,"Inviter")
                }
            }
            if(pair.size<across)Spacer(Modifier.weight(1f))
        }
    }
}

internal fun Calendar.atTime(hour:Int,minute:Int):Long?{
    val c=clone() as Calendar
    c.isLenient=false
    c.set(Calendar.HOUR_OF_DAY,hour)
    c.set(Calendar.MINUTE,minute)
    c.set(Calendar.SECOND,0)
    c.set(Calendar.MILLISECOND,0)
    return runCatching { c.timeInMillis }.getOrNull()
}

@Composable
private fun ClockField(value:Int,unit:String,wrap:Int,step:Int,change:(Int)->Unit){
    Row(Modifier.background(surface,field).padding(3.dp),verticalAlignment=Alignment.CenterVertically){
        listOf(-1,1).forEach{sign->
            if(sign==1)Box(Modifier.width(38.dp),contentAlignment=Alignment.Center){ Short("%02d".format(value),19) }
            val label=if(sign<0)"Diminuer les $unit" else "Augmenter les $unit"
            var focus by remember{mutableStateOf(false)}
            Box(Modifier.size(39.dp).clip(field).onFocusChanged{focus=it.hasFocus}
                .border(2.dp,if(focus)pink else Color.Transparent,field)
                .clickable{change((value+sign*step+wrap)%wrap)},contentAlignment=Alignment.Center){
                Glyph(if(sign<0)Icons.Outlined.Remove else Icons.Outlined.Add,19,pink,label)
            }
        }
    }
}

@Composable
internal fun DateChoice(initial:Long,onConfirm:(Long)->Unit,ready:Boolean,caption:String){
    val today=remember{ Calendar.getInstance() }
    val first=remember(initial){Calendar.getInstance().apply{timeInMillis=initial}}
    var offset by remember(initial){mutableStateOf(0)}
    var hour by remember(initial){mutableStateOf(first.get(Calendar.HOUR_OF_DAY))}
    var minute by remember(initial){mutableStateOf(first.get(Calendar.MINUTE))}
    val chosen=remember(initial,offset){(first.clone() as Calendar).apply{add(Calendar.DATE,offset)}}
    val starts=chosen.atTime(hour,minute)
    val now=System.currentTimeMillis()
    val slots=listOf(0 to 20,0 to 21,1 to 20).mapNotNull{(n,h)->
        val day=(today.clone() as Calendar).apply{add(Calendar.DATE,n)}
        day.atTime(h,if(h==20)30 else 0)?.takeIf{it>now}?.let{it to if(n==0)"Ce soir" else "Demain"}
    }
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        slots.forEach{(ms,label)->
            QuietAction(label+" "+localDate(ms,"HH:mm"),active=ms==starts){
                val time=Calendar.getInstance().apply{timeInMillis=ms}
                offset=daysBetween(first,time)
                hour=time.get(Calendar.HOUR_OF_DAY)
                minute=time.get(Calendar.MINUTE)
            }
        }
    }
    WeekStrip(first,offset,emptyList()){offset=it}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
        Box(Modifier.weight(1f)){Label("Heure locale",16,Color.White,true)}
        ClockField(hour,"heures",24,1){hour=it}
        Short("h",20,muted)
        ClockField(minute,"minutes",60,5){minute=it}
    }
    when{
        starts==null->Label("Cette heure n’existe pas ce jour-là. Choisis une autre heure.",14,pink)
        starts<=System.currentTimeMillis() || starts>today.timeInMillis+365L*86400000L -> Label("Choisis un horaire à venir dans les douze prochains mois.",14,pink)
        ready->Button(caption,accent=true){onConfirm(starts)}
    }
}

@Composable
private fun ScheduleForm(info:JsonObject,team:JsonObject?,initial:Pick,initialTime:Long?,groups:List<JsonObject>,save:(JsonObjectBuilder.()->Unit)->Unit){
    var pick by remember{mutableStateOf(initial)}
    var editing by remember{mutableStateOf(initial.title.isNotBlank() && initial.id.isBlank())}
    var guests by remember{mutableStateOf(setOf<String>())}
    var group by remember{mutableStateOf<JsonObject?>(team)}
    val seed=remember(initialTime){initialTime?:Calendar.getInstance().apply{
        add(Calendar.DATE,1);set(Calendar.HOUR_OF_DAY,20);set(Calendar.MINUTE,30)
    }.timeInMillis}
    val start=remember(seed){Calendar.getInstance().apply{timeInMillis=seed}}
    var hour by remember(seed){mutableIntStateOf(start.get(Calendar.HOUR_OF_DAY))}
    var minute by remember(seed){mutableIntStateOf(start.get(Calendar.MINUTE))}
    var delta by remember(seed){mutableIntStateOf(0)}
    val day=remember(delta,seed){(start.clone() as Calendar).apply{add(Calendar.DATE,delta)}}
    val starts=day.atTime(hour,minute)
    val today=Calendar.getInstance()
    val away=daysBetween(today,day)
    val date=localDate(day.timeInMillis,"EEEE d MMMM").replaceFirstChar{it.uppercase()}
    val ready=pick.title.isNotBlank() && (group!=null || guests.isNotEmpty())
    val contacts=info.rows("contacts").filter{it.str("kind")=="friend"}
    val whenPane:@Composable ColumnScope.()->Unit={
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            if(away>0)IconAction("Jour précédent",Icons.Outlined.ChevronLeft){delta--}
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Short(date,18)}
            if(away<365)IconAction("Jour suivant",Icons.Outlined.ChevronRight){delta++}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
            ClockField(hour,"heures",24,1){hour=it}
            Box(Modifier.padding(horizontal=7.dp)){Short("h",18,muted)}
            ClockField(minute,"minutes",60,5){minute=it}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            for(h in 19..22){
                QuietAction(h.toString()+" h",active=hour==h && minute==0){hour=h;minute=0}
            }
        }
        when{
            starts==null->Label("Cette heure n’existe pas ce jour-là.",14,pink)
            starts<=System.currentTimeMillis() || away>365 ->Label("Choisis un horaire à venir dans les douze prochains mois.",14,pink)
            ready->Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                Button("Programmer la séance",accent=true){
                    save{
                        put("starts",starts)
                        put("film",pick.title.trim())
                        put("imdb",pick.id)
                        if(group!=null)put("club",group!!.str("id"))
                        else put("ids",JsonArray(guests.map{JsonPrimitive(it)}))
                    }
                }
            }
        }
    }
    val whoPane:@Composable ColumnScope.()->Unit={
        FavoriteEntry(-1,pick,editing,{pick=Pick(it);editing=true},{pick=it;editing=false},"",{})
        if(team==null && groups.isNotEmpty()){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                QuietAction("Mes amis",Icons.Outlined.Person,group==null){group=null}
                groups.forEach{g->QuietAction(g.str("name"),Icons.Outlined.Group,group?.str("id")==g.str("id")){group=g}}
            }
        }
        if(group==null){
            if(groups.isEmpty())Short("Invités",16)
            ContactSelector(contacts,guests){guests=it}
        }else{
            val target=group!!
            val names=target.rows("members").filter{it.flag("accepted") && !it.flag("self")}
            if(names.isEmpty())Label("Les membres qui ont rejoint ce groupe recevront l’invitation.",14,pale)
            else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                names.forEach{m->Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Face(m.str("portrait"),m.str("name"),44,m.flag("online"))
                    Short(m.str("name"),13,pale)
                }}
            }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        MokaMoment(if(ready)com.nuvio.tv.ui.components.MokaPose.OK else com.nuvio.tv.ui.components.MokaPose.TICKET,74)
        Column(Modifier.weight(1f)){
            Short(if(team==null)"Nouvelle séance" else "Séance de "+team.str("name"),24)
            Short(date+" à "+"%02d h %02d".format(hour,minute),15,pale,false)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        if(maxWidth>=740.dp){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(26.dp)){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(11.dp),content=whoPane)
                Column(Modifier.width(340.dp).background(surface,RoundedCornerShape(18.dp)).padding(18.dp),
                    verticalArrangement=Arrangement.spacedBy(13.dp),content=whenPane)
            }
        }else Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
            whoPane()
            Rule()
            whenPane()
        }
    }
}

private val answers=mapOf("yes" to "Présent","maybe" to "Peut-être","no" to "Absent","pending" to "En attente")

@Composable
internal fun Agenda(info:JsonObject,client:FriendClient,revision:Long,room:String,watch:OpenParty,
                    team:JsonObject?=null,initial:Pick?=null){
    var page by remember{mutableStateOf(if(initial!=null)"new" else "list")}
    val scroll=LocalLoungeScroll.current
    LaunchedEffect(page){scroll?.scrollTo(0)}
    var preset by remember{mutableStateOf(initial?:Pick(""))}
    var initialTime by remember{mutableStateOf<Long?>(null)}
    var selected by remember{mutableStateOf<LocalDate?>(null)}
    var month by remember{mutableStateOf(YearMonth.now())}
    var teams by remember{mutableStateOf(emptyList<JsonObject>())}
    var teamError by remember{mutableStateOf(false)}
    LaunchedEffect(team?.str("id"),revision){
        if(team==null)try{
            teams=client.call("f-groups").rows("groups").filter{it.flag("accepted") && (it.str("total").toIntOrNull()?:0)>1}
            teamError=false
        }catch(e:CancellationException){throw e}
        catch(_:Exception){teamError=true}
    }
    val today=remember{Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,12)}}
    var editing by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var revisionLocal by remember{mutableStateOf(0)}
    var data by remember(page){mutableStateOf<JsonObject?>(null)}
    val scope=rememberCoroutineScope()
    val club=team?.str("id").orEmpty()
    fun go(next:String){
        editing=false;confirm=false;error="";page=next
    }
    androidx.activity.compose.BackHandler(enabled=page!="list" || selected!=null){
        when{
            confirm->confirm=false
            editing->editing=false
            page!="list"->go("list")
            else->selected=null
        }
    }
    LaunchedEffect(page,revision,revisionLocal){
        if(page=="new")return@LaunchedEffect
        try{
            data=if(page=="list")client.call("f-calendar"){put("club",club)}
            else client.call("f-event"){put("event",page)}
            error=""
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if((e as? FriendError)?.status in listOf(401,403,409,410))data=null
            error=(e as? FriendError)?.reason?:"Agenda indisponible."
        }
    }
    fun act(action:String,body:JsonObjectBuilder.()->Unit={}){
        if(busy)return
        busy=true
        scope.launch{
            try{
                val result=client.call("f-$action"){if(action!="schedule")put("event",page);body()}
                if(action=="cancel")selected=null
                go(when(action){"schedule"->result.str("id");"cancel"->"list";else->page})
                revisionLocal++
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=(e as? FriendError)?.reason?:"Vérifie la date et tes invités."}
            finally{busy=false}
        }
    }
    val canBook=team!=null || LocalHasFriends.current || teams.isNotEmpty()
    if(page!="list")QuietAction("Retour au calendrier",Icons.Outlined.ArrowBack){go("list")}
    if(teamError)Label("Tes groupes sont momentanément indisponibles.",14,pink)
    if(error!="")Label(error,15,pink)
    if(page=="new"){
        ScheduleForm(info,team,preset,initialTime,teams){act("schedule",it)}
        return
    }
    val value=data?:run{if(error.isBlank())PendingScene() else QuietAction("Réessayer",Icons.Outlined.Refresh){revisionLocal++};return}
    if(page=="list"){
        val events=value.rows("events").filter{it.str("starts").toLongOrNull()!=null}
        fun dateOf(e:JsonObject)=Instant.ofEpochMilli(e.str("starts").toLong()).atZone(ZoneId.systemDefault()).toLocalDate()
        fun create(day:LocalDate){
            initialTime=day.atTime(20,30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            preset=Pick("")
            go("new")
        }
        if(selected!=null && events.count{dateOf(it)==selected}>1) {
            events.filter{dateOf(it)==selected}.forEach{e->SessionRow(e){go(e.str("id"))}}
        }
        CinemaMonth(month,selected,events,{month=it;selected=null}){day->
            selected=day
            val bookings=events.filter{dateOf(it)==day}
            when {
                bookings.isEmpty() && canBook->create(day)
                bookings.size==1->go(bookings.first().str("id"))
            }
        }
        val visible=events.filter{selected==null || dateOf(it)==selected}
        val day=selected
        if(day!=null){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                QuietAction("Toutes les séances",Icons.Outlined.CalendarToday){selected=null}
                if(canBook && day>=LocalDate.now())QuietAction("Ajouter une séance",Icons.Outlined.Add){create(day)}
            }
        }
        if(!canBook)OpenInvite()
        if(selected==null || visible.size<=1)visible.forEach{e->SessionRow(e){go(e.str("id"))}}
        return
    }
    val yes=value.str("answer")=="yes"
    val mine=value.flag("mine")
    val time=value.str("starts").toLongOrNull() ?: run{Label("Séance indisponible.");return}
    if(!mine){
        Label("Ton pseudo et ta réponse seront visibles par les participants.",14)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            answers.filterKeys{it!="pending"}.forEach{(key,label)->
                Button(label,accent=value.str("answer")==key){act("answer"){put("answer",key)}}
            }
        }
    }
    if(editing){
        Label("Les invités devront confirmer le nouvel horaire.")
        DateChoice(time,{t->act("reschedule"){put("starts",t)}},true,"Enregistrer le nouvel horaire")
        TextAction("Conserver l’horaire"){editing=false}
        return
    }
    Ticket(value)
    val ticketMode=value.flag("tickets")
    val admitted=!ticketMode || value.str("torn").isNotBlank()
    if(ticketMode && yes) Admission(value,busy){act("tear"){put("starts",time)}}
    if(admitted && mine && room.isNotEmpty() && time<=System.currentTimeMillis()+3600000L)
        Button("Inviter les présents dans ma séance Together"){act("screen-room"){put("room",room)}}
    else if(admitted && !mine && yes && value.str("room").isNotBlank())
        Button("Ouvrir la séance Together",accent=true){watch(value.str("room"))}
    if(mine && (room.isEmpty() || time>System.currentTimeMillis()+3600000L))Label("À partir d’une heure avant la séance, crée une séance Together dans le lecteur et reviens ici pour inviter les présents.",14)
    value.rows("guests").forEach{guest->
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Face(guest.str("portrait"),guest.str("name"),30)
            Box(Modifier.weight(1f)){Short(guest.str("name"))}
            Short(answers[guest.str("answer")].orEmpty(),14,muted)
        }
    }
    if(mine){
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            if(confirm){
                Button("Conserver la séance"){confirm=false}
                Button("Confirmer l’annulation"){act("cancel")}
            } else{
                if(time>System.currentTimeMillis()) TextAction("Modifier l’horaire"){editing=true}
                TextAction("Annuler la séance"){confirm=true}
            }
        }
    }
}

internal fun daysBetween(a:Calendar,b:Calendar):Int{
    fun day(c:Calendar)=java.time.LocalDate.of(c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH)).toEpochDay()
    return (day(b)-day(a)).toInt()
}

@Composable
internal fun WeekStrip(first:Calendar,selected:Int?,events:List<JsonObject>,select:(Int)->Unit){
    fun date(n:Int)=(first.clone() as Calendar).apply{add(Calendar.DATE,n)}
    val focus=selected?:0
    val day=date(focus)
    val today=Calendar.getInstance()
    val start=focus-(day.get(Calendar.DAY_OF_WEEK)+5)%7
    val dots=events.mapNotNull{it.str("starts").toLongOrNull()?.let{ms->localDate(ms,"yyyyMMdd")}}.toSet()
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){Short(localDate(day.timeInMillis,"MMMM yyyy").replaceFirstChar{it.uppercase()},18)}
        val n=daysBetween(first,today)
        QuietAction("Aujourd’hui",active=selected==n){select(n)}
        IconAction("Semaine précédente",Icons.Outlined.ChevronLeft){select(focus-7)}
        IconAction("Semaine suivante",Icons.Outlined.ChevronRight){select(focus+7)}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
        repeat(7){i->
            val n=start+i
            val ms=date(n).timeInMillis
            val lit=n==selected
            val booked=localDate(ms,"yyyyMMdd") in dots
            val shape=RoundedCornerShape(14.dp)
            var focusDay by remember{mutableStateOf(false)}
            Column(Modifier.weight(1f).clip(shape).background(if(lit)pink else surface)
                .onFocusChanged{focusDay=it.isFocused}.border(2.dp,if(focusDay)Color.White else Color.Transparent,shape)
                .clickable(onClickLabel=localDate(ms,"EEEE d MMMM")){select(n)}.padding(vertical=7.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)){
                Short(localDate(ms,"EEE").removeSuffix("."),13,if(lit)night else muted,false)
                Short(localDate(ms,"d"),19,if(lit)night else if(daysBetween(today,date(n))==0)pink else Color.White)
                Box(Modifier.size(5.dp).background(if(!booked)Color.Transparent else if(lit)night else pink,androidx.compose.foundation.shape.CircleShape))
            }
        }
    }
}

@Composable
internal fun SessionRow(e:JsonObject,open:()->Unit){
    val time=e.str("starts").toLongOrNull()?:return
    Tile(Modifier.fillMaxWidth(),false,open){
        TitleArt(e.str("film"),e.str("imdb"),54)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Short(localDate(time,"EEEE d MMMM 'à' HH:mm").replaceFirstChar{it.uppercase()},14,pink)
            Short(e.str("film"),19)
            Short(e.str("team").ifBlank{"Organisé par "+e.str("host")},14,muted,false)
        }
        Short(if(e.flag("mine"))"Mon billet" else if(e.str("answer")=="pending")"Répondre" else answers[e.str("answer")].orEmpty(),14,pale)
        Glyph(Icons.Outlined.ChevronRight)
    }
}

@Composable
internal fun CinemaMonth(month:YearMonth,selected:LocalDate?,events:List<JsonObject>,shift:(YearMonth)->Unit,choose:(LocalDate)->Unit){
    val today=LocalDate.now()
    val first=month.atDay(1)
    val pad=first.dayOfWeek.value-1
    val booked=events.groupBy{Instant.ofEpochMilli(it.str("starts").toLong()).atZone(ZoneId.systemDefault()).toLocalDate()}
    val format=DateTimeFormatter.ofPattern("EEEE d MMMM yyyy",Locale.FRENCH)
    val title=first.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.FRENCH)).replaceFirstChar{it.uppercase()}
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xff19171d))){
        val tiny=maxWidth<600.dp
        Column(Modifier.fillMaxWidth().padding(if(tiny)10.dp else 18.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){Short(title,if(tiny)18 else 24)}
                if(month!=YearMonth.from(today))TextAction("Aujourd’hui"){shift(YearMonth.from(today))}
                if(month>YearMonth.from(today))IconAction("Mois précédent",Icons.Outlined.ChevronLeft){shift(month.minusMonths(1))}
                if(month<YearMonth.from(today.plusDays(365)))IconAction("Mois suivant",Icons.Outlined.ChevronRight){shift(month.plusMonths(1))}
            }
            Row(Modifier.fillMaxWidth()){
                listOf("Lun","Mar","Mer","Jeu","Ven","Sam","Dim").forEachIndexed{i,d->
                    Box(Modifier.weight(1f).padding(5.dp)){Short(d,13,if(i>4)pink else muted,false)}
                }
            }
            repeat((pad+month.lengthOfMonth()+6)/7){week->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    repeat(7){weekday->
                        val n=week*7+weekday-pad+1
                        if(n !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f))
                        else{
                            val day=month.atDay(n)
                            val list=booked[day].orEmpty()
                            val film=list.firstOrNull()
                            val enabled=(day>=today && day<=today.plusDays(365)) || film!=null
                            val lit=day==selected
                            val shape=RoundedCornerShape(9.dp)
                            var focused by remember(day){mutableStateOf(false)}
                            Box(Modifier.weight(1f).height(if(tiny)51.dp else 64.dp).clip(shape)
                                .background(when{lit->pink;!enabled->Color(0xff1d1b21);else->Color(0xff2b2830)})
                                .onFocusChanged{focused=it.isFocused}
                                .semantics{contentDescription=day.format(format)+if(film==null)"" else ", "+list.joinToString{it.str("film")}}
                                .clickable(enabled=enabled,role=Role.Button,onClickLabel=if(film==null)"Créer une séance" else "Voir les séances"){choose(day)}
                                .border(if(focused)2.dp else 1.dp,if(focused)Color.White else if(day==today || lit)pink else Color.Transparent,shape)){
                                if(film!=null){
                                    val id=film.str("imdb")
                                    Still(if(id.isNotBlank())"hd-"+id else "interstellar",Modifier.matchParentSize())
                                    Box(Modifier.matchParentSize().background(Color.Black.copy(.52f)))
                                    Box(Modifier.align(Alignment.BottomStart).padding(5.dp)){
                                        Short(if(tiny)localDate(film.str("starts").toLong(),"HH:mm") else film.str("film"),12)
                                    }
                                    if(list.size>1)Box(Modifier.align(Alignment.TopEnd).padding(4.dp)){Short("+"+(list.size-1),12,pink)}
                                }
                                Box(Modifier.padding(6.dp)){
                                    Short(n.toString(),14,when{!enabled->Color(0xff837f88);lit && film==null->night;day==today->pink;else->Color.White})
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if(events.isEmpty())Row(verticalAlignment=Alignment.CenterVertically){
        MokaMoment(com.nuvio.tv.ui.components.MokaPose.WELCOME,66)
        Label("Choisis un jour pour organiser une séance.",15,pale)
    }
}
