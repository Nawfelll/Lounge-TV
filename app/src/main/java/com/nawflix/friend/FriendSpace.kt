package com.nawflix.friend

import com.nuvio.tv.core.party.*
import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*

internal val LocalLoungeScroll=staticCompositionLocalOf<ScrollState?>{null}

internal data class FriendAccess(val token: String,val visible: Boolean,val sharing: Boolean,val recording:Boolean=false,val ask:Boolean=true) {
    fun encode() = "$token|$visible|$sharing|$recording|$ask"
    companion object {
        fun read(value: String?): FriendAccess? {
            val parts = value?.split('|') ?: return null
            return if(parts.size in 3..5 && parts.first().length == 64)
                FriendAccess(parts.first(),parts[1].toBoolean(),parts[2].toBoolean(),parts.getOrNull(3).toBoolean(),parts.getOrNull(4)!="false") else null
        }
    }
}

internal fun friendStore(account: String) = "amis_tv_google_" + fingerprint(account)
internal fun friendInput(raw: String) = raw.uppercase().filter(Char::isLetterOrDigit).take(12)
internal fun isHandle(value:String)=Regex("^.{1,24}#[0-9]{4}$").matches(value.trim())
internal fun cleanAddress(raw:String):String{
    val text=raw.trim()
    if('#' in text) return text.substringBeforeLast('#').trimEnd()+"#"+text.substringAfterLast('#').trim()
    return text.uppercase().replace(Regex("[\\s-]"),"")
}
internal fun isFriendAddress(input:String) = isHandle(input) || Regex("^[FN][A-HJ-NP-Z2-9]{11}$").matches(input)
internal fun JsonObject.address()=str("handle").ifBlank{str("tag")}
internal fun sharingTitle(title: String): String {
    val safe = title.trim()
    return if (safe.contains("/") || safe.contains("\\") || safe.contains("://") ||
        safe.any { it.isISOControl() } ||
        Regex("\\.(mkv|avi|mp4|m4v|mov|ts|wmv|webm|flv|mpg|mpeg|m2ts|iso|vob)\\b",RegexOption.IGNORE_CASE).containsMatchIn(safe)) ""
        else safe.take(96).dropLastWhile { it.isHighSurrogate() }
}

internal fun friendRefreshDue(tab:String,elapsedSeconds:Long):Boolean {
    val period=when(tab){
        "Amis","Soirée" -> 8
        "Profil" -> 20
        "Groupes" -> 6
        "Activité" -> 40
        else -> 90
    }
    return elapsedSeconds>=period
}

// One publisher at the application root, never tied to a particular dialog or a friend list.
internal object FriendPresence {
    val playing = MutableStateFlow("")
    val foreground = MutableStateFlow(true)
    suspend fun awaitForeground() {
        if (!foreground.value) foreground.first { it }
    }
    private var publishing: Job? = null
    private var credentials:Job?=null
    @Synchronized
    fun start(repo: PartyRepository,identity: () -> String?, load:(String)->String?) {
        publishing?.cancel()
        credentials?.cancel()
        credentials=CoroutineScope(Dispatchers.IO).launch{monitorLoungeSession(identity,load)}
        publishing = CoroutineScope(Dispatchers.IO).launch {
            var last: FriendAccess? = null
            var previous = ""
            var time = 0L
            var disabled: String? = null
            var warmed: String? = null
            while (isActive) {
                var updating: String? = null
                try {
                    val account = if (foreground.value) identity() else null
                    val access = account?.let { FriendAccess.read(load(friendStore(it))) }
                    // Only reads this profile's own page: friends see nothing of it, even when invisible.
                    if (access != null && warmed != access.token) {
                        warmed = access.token
                        val reader = FriendClient(friendDomain,access.token,{ identity()==account && foreground.value },repo)
                        launch { delay(3000); LastLounge.warm(reader, access.token) }
                    }
                    val cfg = access?.takeIf { it.visible && foreground.value }
                    val old = last
                    if (old != null && old.token != cfg?.token) {
                        last = null
                        previous = ""
                        runCatching { FriendClient(friendDomain,old.token,{true},repo).call("f-away") }
                    }
                    if (cfg == null) disabled = null
                    else if (disabled != cfg.token) {
                        updating = cfg.token
                        val title = if (cfg.sharing) sharingTitle(playing.value) else ""
                        val now = System.currentTimeMillis()
                        if (cfg != last || title != previous || now-time !in 0L..40000L) {
                            val api = FriendClient(friendDomain,cfg.token,{ identity()==account && foreground.value },repo)
                            val result = api.call("f-pulse") { if (title.isNotBlank()) put("title",title) }
                            if (!result.flag("active")) disabled = cfg.token
                            last = cfg
                            previous = title
                            time = now
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    if ((e as? FriendError)?.status == 401) disabled = updating
                    delay(20000)
                }
                // Let the first background pass send f-away before sleeping until resume.
                if (last == null && !foreground.value) awaitForeground() else delay(4000)
            }
        }
    }
    fun stop() { credentials?.cancel();publishing?.cancel(); playing.value = "" }
}

/** What the Lounge page showed last, in memory only and for the same connection only. */
internal object LastLounge {
    @Volatile private var last: Pair<String, JsonObject>? = null
    @Volatile private var films: Pair<String, List<JsonObject>>? = null
    fun of(token: String?): JsonObject? = last?.takeIf { !token.isNullOrEmpty() && it.first == token }?.second
    fun filmsOf(token: String?): List<JsonObject> = films?.takeIf { !token.isNullOrEmpty() && it.first == token }?.second.orEmpty()
    fun keep(token: String, state: JsonObject) { last = if (token.isEmpty()) null else token to state }
    fun keepFilms(token: String, entries: List<JsonObject>) { films = if (token.isEmpty()) null else token to entries }
    fun clear() { last = null; films = null }

    /** Reads what the page starts with, once the home page is calm: its first opening does not wait for the network. */
    suspend fun warm(client: FriendClient, token: String) {
        try {
            loadPortraits()
            if (of(token) == null) keep(token, client.call("f-state"))
            if (filmsOf(token).isEmpty()) keepFilms(token, recentFilms(client))
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { }
    }
}

@Composable
internal fun ColumnScope.FriendSpace(
    repo: PartyRepository, account: String, valid: () -> Boolean,
    load: (String) -> String?, save: (String,String) -> Unit, close: () -> Unit, watch:(String)->Unit, settings:()->Unit, profileName:String, guide:Boolean=false, privacy:Boolean=false,
) {
    val storage = remember { friendStore(account) }
    val start = remember { FriendAccess.read(load(storage)) }
    var token by remember { mutableStateOf(start?.token.orEmpty()) }
    var name by remember { mutableStateOf(cleanAlias(profileName).takeIf(::usableAlias).orEmpty()) }
    var code by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf("") }
    var focus by remember { mutableStateOf("") }
    var pcOpen by remember{mutableStateOf(false)}
    var preferences by remember{mutableStateOf(privacy)}
    var section by remember{mutableStateOf("Confidentialité")}
    var pickPortrait by remember{mutableStateOf(false)}
    var alert by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(if(privacy)"Profil" else "Amis") }
    var panel by remember { mutableStateOf("") }

    // The last answer of this session shows at once; the "state" call below brings it up to date.
    var profile by remember { mutableStateOf(LastLounge.of(start?.token)) }
    var busy by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(start?.ask ?: true) }
    var serial by remember { mutableStateOf(0L) }

    val tourKey="tour349_"+storage
    var tour by remember(account){mutableStateOf(if(guide && load(tourKey)!="done")0 else -1)}
    var history by remember{mutableStateOf(false)}
    val party by repo.state.collectAsState()
    val room = party.party?.takeIf { it.isHost && it.connected }?.code.orEmpty()
    var loading by remember { mutableStateOf(start != null && profile == null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    fun reset() {
        
        save(storage,"")
        LastLounge.clear()
        token = ""; name = cleanAlias(profileName).takeIf(::usableAlias).orEmpty(); section="Confidentialité"; profile = null; tab = "Amis"
        focus = ""; panel = ""; entry = ""; code = ""; ask=true;pickPortrait=false;close()
    }
    suspend fun perform(action: String, auto: Boolean = false, body: JsonObjectBuilder.() -> Unit = {}) {
        if (busy) return
        busy = true
        refreshing = auto
        val registering = token.isEmpty()
        try {
            if (!valid()) { close(); return }
            if (!auto) { alert = ""; notice = "" }
            if (token.isEmpty()) { close(); return }
            val client = FriendClient(friendDomain,token,valid,repo)
            val result = client.call("f-$action",body)
            if(!valid()){close();return}
            if (result.flag("deleted") || result.flag("signedOut")) { reset(); return }
            if (result.str("me").isBlank()) throw FriendError("Le profil Lounge est indisponible.")
            val stored = withContext(Dispatchers.IO) { load(storage) }
            if (!valid()) { close(); return }
            // Keep writes serialized with the local rating preference.
            val enabled = FriendAccess(token,result.flag("visible"),result.flag("sharing"),result.flag("recording"),ask)
            val encoded = enabled.encode()
            if (stored != encoded) save(storage,encoded)
            if (result.str("code").isNotEmpty()) code = result.str("code")
            if (code.startsWith("F") && !result.flag("invitation") || code.startsWith("T") && !result.flag("deviceLink")) code = ""
            if (tab=="Ajouter" && profile?.flag("invitation")==true && !result.flag("invitation") && result.rows("contacts").any{it.str("kind")=="request"}) tab="Amis"
            if (action in listOf("link","request","accept","remove","account")) {
                tab="Amis"; focus=""; entry=""
            }
            if (action=="request") notice="Demande envoyée."
            if (action=="note") { panel=""; notice="Recommandation envoyée." }
            if (action=="profile"){
                pickPortrait=false
                if(profile?.needsAlias()==true) {tab="Amis";focus="";notice=""}
                else notice="Profil enregistré."
            }
            if (action=="rotate") notice="Identifiant renouvelé. Tes amis restent dans ta liste."
            if (action=="revoke") notice="Les autres appareils sont déconnectés."
            if (action=="privacy") notice=if(enabled.visible) "Visibilité mise à jour." else "Tu es invisible sur cet appareil."
            if (action=="remove" || action=="delete") panel=""
            if (auto && alert.startsWith("Connexion")) alert=""
            if(action=="thanks")notice="Ton retour a été envoyé."
            if(action=="custom")notice="Profil mis à jour."
            if(action=="offer")notice="Invitation envoyée."
            if(action=="knock")notice="Demande envoyée pour 15 minutes."
            serial++
            
            profile = result
            LastLounge.keep(token,result)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val status = (e as? FriendError)?.status
            if (forgetDevice(status,registering)) reset()
            alert = when(status) {
                422 -> "Note d’abord ce film dans ton historique Lounge."
                410 -> "Identifiant inconnu, invitation expirée ou demande déjà envoyée."
                409 -> if(action=="profile")"Cet identifiant est pris. Choisis quatre autres chiffres ou change de pseudo." else "La liste a changé. Actualise tes amis."
                else -> (e as? FriendError)?.reason ?: "Connexion au service Lounge impossible."
            }
        } finally { busy=false; refreshing=false; loading=false }
    }
    fun run(action: String,body: JsonObjectBuilder.() -> Unit = {}) {
        if (busy && !refreshing) return
        scope.launch {
            if (refreshing) snapshotFlow { refreshing }.first { !it }
            perform(action,false,body)
        }
    }
    LaunchedEffect(Unit) {
        if (token.isNotEmpty()) perform("state",true)
        var refreshedAt = kotlin.time.TimeSource.Monotonic.markNow()
        while(isActive) {
            delay(1000)
            FriendPresence.awaitForeground()
            if (!valid()) { close(); break }
            if (friendRefreshDue(tab,refreshedAt.elapsedNow().inWholeSeconds) && !busy && profile!=null && FriendPresence.foreground.value){
                perform("state",true)
                refreshedAt=kotlin.time.TimeSource.Monotonic.markNow()
            }
        }
    }

    LaunchedEffect(tab,focus,history,section,pcOpen,preferences) { scroll.scrollTo(0); panel="" }
    LaunchedEffect(notice) { if (notice.isNotBlank()) {delay(4500);notice=""} }
    val info = profile
    val tag = info?.address().orEmpty()
    fun navigate(next:String){
        history=false;preferences=false;pcOpen=false
        tab=next;pickPortrait=false;focus="";panel="";alert="";notice="";entry=""
    }
    val friends=info?.rows("contacts").orEmpty().filter{it.str("kind")=="friend"}
    if(info!=null && !info.needsAlias()){
        Column(Modifier.fillMaxWidth()) {
            androidx.activity.compose.BackHandler(enabled=pcOpen || preferences || history || panel.isNotEmpty() || focus.isNotEmpty() || tab=="Ajouter" || pickPortrait){
                when{
                    pcOpen->pcOpen=false
                    panel.isNotEmpty()->panel=""
                    pickPortrait->pickPortrait=false
                    privacy && preferences->settings()
                    preferences || history->navigate("Profil")
                    else->navigate("Amis")
                }
            }
            LoungeTabs(if(tab=="Ajouter")"Amis" else tab,info,if(repo.available.collectAsState().value)({watch("")}) else null){next->
                if(tour>=0)tour=tourStops.indexOfFirst{it.first==next}
                navigate(next)
            }
            if(tour>=0)Guide(tour,{tour=it;navigate(tourStops[it].first)}){
                save(tourKey,"done");tour=-1;navigate("Amis")
            }
        }
    }
    CompositionLocalProvider(
        LocalLoungeScroll provides scroll,
        LocalInvite provides {navigate("Ajouter")},
        LocalHasFriends provides friends.isNotEmpty(),
        LocalRecord provides (info?.flag("recording")==true),
        LocalHistorySettings provides {navigate("Profil");preferences=true}
    ){
    if (alert.isNotEmpty()) Label(alert,14,pink)
    if (notice.isNotEmpty()) Label(notice,14,Color.White)
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        if (loading) {
            PendingScene()
        } else if (info == null) {
            if (busy) {
                PendingScene()
            } else if (token.isNotEmpty()) {
                Button("Réessayer") { run("state") }
            } else {
                Button("Continuer avec Google",accent=true,click=close)
            }
        } else if(info.needsAlias()) {
            FirstAlias(profileName,info.str("portrait"),busy){newName,digits->
                run("profile"){put("name",newName);if(digits.isNotEmpty())put("digits",digits);put("avatar",info.str("portrait"))}
            }
        } else if(tab=="Activité") {
            val client=FriendClient(friendDomain,token,valid,repo)
            Rewind(client,info.flag("recording"))
            Rule()
            Ranking(client,true,serial)
        } else if(tab=="Soirée"){
            Agenda(info,FriendClient(friendDomain,token,valid,repo),serial,room,watch)
        } else if(tab=="Groupes"){
            FriendGroups(info,FriendClient(friendDomain,token,valid,repo),serial,room,watch)
        } else if(tab=="Ajouter") {
            QuietAction("Retour aux amis",Icons.Outlined.ArrowBack){navigate("Amis")}
            InvitePage(tag,code,entry,{entry=it;alert=""},{
                val address=cleanAddress(entry)
                when {
                    address.isNotBlank() && (address.equals(tag,true)||address==info.str("tag")) -> alert="Demande son identifiant à ton ami."
                    isFriendAddress(address) -> run("request"){put("code",address)}
                    else -> alert="Vérifie le pseudo et les quatre chiffres après le #."
                }
            },{run("code")})
        } else if (tab=="Profil") {
            if(pcOpen){
                PcShelf(FriendClient(friendDomain,token,valid,repo),valid){pcOpen=false}
            }else if(preferences){
                QuietAction(if(privacy)"Retour aux paramètres" else "Retour au profil",Icons.Outlined.ArrowBack){if(privacy)settings() else preferences=false}
                CompositionLocalProvider(LocalSmall provides true){
                    SettingsPane(info,section,{section=it},ask,{
                        ask=!ask
                        FriendAccess.read(load(storage))?.let{save(storage,it.copy(ask=ask).encode())}
                    },code,settings,::run)
                }
            }else if(history){
                QuietAction("Retour au profil",Icons.Outlined.ArrowBack){history=false}
                var album by remember{mutableStateOf(false)}
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    QuietAction("Visionnages",Icons.Outlined.History,!album){album=false}
                    QuietAction("Mes billets",Icons.Outlined.ConfirmationNumber,album){album=true}
                }
                val currentClient=FriendClient(friendDomain,token,valid,repo)
                if(album)TicketAlbum(currentClient) else HistoryPanel(currentClient,"mine",version=serial)
            }else ProfileDesign(info,FriendClient(friendDomain,token,valid,repo),pickPortrait,{pickPortrait=it},
                {portrait->run("profile"){put("name",info.str("me"));put("avatar",portrait)}},
                {preview->
                    LoungeProfile(preview,profileName,::run,{history=true}){pickPortrait=true}
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        QuietAction("Mon PC",Icons.Outlined.Computer){pcOpen=true}
                        QuietAction("Confidentialité et compte",Icons.Outlined.Settings){preferences=true}
                    }
                }
            ){banner,titles,frame->
                run("custom"){
                    put("banner",banner)
                    put("ornament",frame)
                    put("favorites",JsonArray(titles.map{JsonPrimitive(it.title)}))
                    put("art",JsonArray(titles.map{JsonPrimitive(it.id)}))
                }
            }
        } else {
            val all=info.rows("contacts")
            val current=all.find { it.str("id")==focus }
            if (current!=null && current.str("kind")=="friend") {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    QuietAction("Retour aux amis",Icons.Outlined.ArrowBack) { focus="" }
                    Spacer(Modifier.weight(1f))
                    IconAction("Options de l’amitié",Icons.Outlined.MoreHoriz){ panel=if(panel=="more")"" else "more" }
                }
                when(panel){
                    "more"->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                        QuietAction("Retirer cet ami",Icons.Outlined.PersonRemove){panel="remove"}
                    }
                    "remove"->{
                        Label("Retirer "+current.str("name")+" de tes amis et arrêter le partage ?",15,pink)
                        ConfirmActions("Confirmer le retrait",{panel=""}){ run("remove"){put("id",focus)} }
                    }
                }
                ProfileCover(current,current.str("name"),current.str("portrait"),when{
                    current.str("title").isNotBlank()->"En séance"
                    current.flag("online")->"En ligne"
                    else->"Hors ligne"
                })
                Visit(current,room,watch){action,code->
                    run(action){put("id",focus);if(code.isNotEmpty())put("room",code)}
                }
                if(current.str("thanks").isNotBlank()){
                    LoungeBubble{
                    Short("Merci pour "+current.str("thanks")+" !   "+current.str("rating")+"/5",16,pink)
                    QuietAction("Masquer ce retour",Icons.Outlined.Close){run("dismiss-reply"){put("id",focus)}}
                    }
                }
                if(current.str("suggestion").isNotBlank()) {
                    LoungeBubble{
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(15.dp)){
                            TitleArt(current.str("suggestion"),current.str("suggestedArt"),55)
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                Short(current.str("name")+" te conseille",14,pink)
                                Short(current.str("suggestion"),21)
                            }
                            QuietAction("Masquer",Icons.Outlined.Close){run("dismiss"){put("id",focus)}}
                        }
                        QuietAction("Remercier avec ma note",Icons.Outlined.StarOutline) {
                            run("thanks"){put("id",focus);put("title",current.str("suggestion"))}
                        }
                    }
                }
                FriendTools(current,panel,{panel=it},{pick->
                    run("note"){put("id",focus);put("title",pick.title);if(pick.id.isNotBlank())put("imdb",pick.id)}
                }){
                    key(focus){HistoryPanel(FriendClient(friendDomain,token,valid,repo),"friend",focus,serial)}
                }
            } else {
                val received=all.filter { it.str("kind")=="request" }
                val sent=all.filter { it.str("kind")=="sent" }
                if(all.isEmpty()){
                    Feature("miller","Invite ton premier ami",
                        if(tag.isNotBlank())"Partage ton identifiant ou ajoute un ami avec le sien." else "Échangez vos coups de cœur et choisissez ensemble votre prochaine séance.",
                        height=318){
                        if(tag.isNotBlank())InvitationCode(tag)
                        OpenInvite()
                    }
                    QuietAction("Actualiser",Icons.Outlined.Refresh){run("state")}
                } else {
                    if(friends.isNotEmpty())RecentlyWatched(FriendClient(friendDomain,token,valid,repo),token,serial)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Button("Ajouter un ami",accent=true,icon=Icons.Outlined.PersonAdd){navigate("Ajouter")}
                        Spacer(Modifier.weight(1f))
                        QuietAction("Actualiser",Icons.Outlined.Refresh){run("state")}
                    }
                }
                friends.filter{it.str("room").isNotBlank()}.forEach{guest->
                    LoungeBubble{
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Face(guest.str("portrait"),guest.str("name"),40)
                            Box(Modifier.weight(1f)){Short(guest.str("name")+" t’invite à une séance",16)}
                            Button("Rejoindre",accent=true){watch(guest.str("room"))}
                            QuietAction("Refuser"){run("door"){put("id",guest.str("id"))}}
                        }
                    }
                }
                MakeRoom(friends.filter{it.flag("online")}.map{it.str("id")},Modifier.size(90.dp))
                val picks = friends.filter { it.str("suggestion").isNotBlank() }
                if (picks.isNotEmpty()) {
                    Section("Conseils de tes amis")
                    picks.take(3).forEach { contact ->
                        Tile(Modifier.fillMaxWidth(),false,{ focus=contact.str("id") }) {
                            TitleArt(contact.str("suggestion"),contact.str("suggestedArt"))
                            Column(Modifier.weight(1f).padding(horizontal=5.dp)) {
                                Short(contact.str("suggestion"),18,Color.White)
                                Short("Conseillé par " + contact.str("name"),14,pink,false)
                            }
                            Glyph(Icons.Outlined.ChevronRight)
                        }
                    }
                }
                if(friends.isNotEmpty())FriendGallery(friends){focus=it}
                for ((heading,rows) in listOf("Demandes reçues" to received,"En attente" to sent)) {
                    if(rows.isNotEmpty())Section(heading)
                    rows.forEach { contact ->
                        val id=contact.str("id")
                        key(id) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Face(contact.str("portrait"),contact.str("name"),46)
                                Box(Modifier.weight(1f)){ Short(contact.str("name")) }
                                val accept=contact.str("kind")=="request"
                                if(accept) Button("Accepter",accent=true) { run("accept"){put("id",id)} }
                                Button(if(accept) "Refuser" else "Annuler") { run("remove"){put("id",id)} }
                            }
                        }
                    }
                }
            }
        }
    }
}

}

@Composable
internal fun FriendPicker(current:String,name:String,expanded:Boolean=false,change:((Boolean)->Unit)?=null,choose:(String)->Unit) {
    var local by remember { mutableStateOf(false) }
    val open=if(change!=null)expanded else local
    fun show(value:Boolean){ if(change==null)local=value else change(value) }
    var q by remember { mutableStateOf("") }
    var index by remember(q) { mutableStateOf(0) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Box(Modifier.clickable(onClickLabel="Modifier la photo"){show(!open)}){ Face(current,name,48) }
        Box(Modifier.weight(1f)){Short("Photo de profil",16,pale)}
        QuietAction(if(open)"Fermer les portraits" else "Choisir mon portrait",Icons.Outlined.Face) {show(!open)}
    }
    if (!open) return
    val gallery=remember{BringIntoViewRequester()}
    LaunchedEffect(Unit){withFrameNanos{};gallery.bringIntoView()}
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(gallery),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Entry(q,"Personnage ou œuvre",60) { q=it }
    val pairs = LocalPortraits.current.pairs
    val list = remember(pairs,q) {
        val words = q.searchable().split(' ').filter(String::isNotEmpty)
        val local=loungePortraits.map { art->
            val source=hdArt[art.film] ?: hdArt.getValue("hd-tt0066207")
            Triple(art.key,art.label,source.title+" "+source.original)
        }
        (local+pairs.flatMap { pair -> listOf(true,false).map { side ->
            Triple(pair.head(side), pair.role(side), pair.str("title"))
        } }).filter { (_,name,work) ->
            val label = (name+" "+work).searchable()
            words.all { it in label }
        }.distinctBy { it.first }
    }
    if(list.isEmpty() && pairs.isEmpty())Label("Chargement des portraits…",14) else if(list.isEmpty()) Label("Aucun portrait trouvé.",14)
    list.drop(index*9).take(9).chunked(if(LocalSmall.current)2 else 3).forEach { line ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            line.forEach { (img,name) ->
                Tile(Modifier.weight(1f),img==current,{ choose(img);show(false) }) {
                    Face(img,name,46)
                    Box(Modifier.weight(1f)) { Short(name,14) }
                }
            }
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if(index>0) TextAction("Précédent") { index-- }
        if((index+1)*9<list.size) TextAction("Suivant") { index++ }
        TextAction("Garder mon initiale") { choose("");show(false) }
    }
    }
}
