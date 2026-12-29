package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

@Composable
internal fun PlayerFriends(room:String,free:Boolean,canStart:Boolean,start:()->Unit,back:()->Unit){
    val focus=remember{FocusRequester()}
    var contacts by remember{mutableStateOf<List<JsonObject>?>(null)}
    var note by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var revision by remember{mutableIntStateOf(0)}
    LaunchedEffect(Unit){
        withFrameNanos{}
        runCatching{focus.requestFocus()}
    }
    LaunchedEffect(revision){
        while(isActive){
            try{
                FriendPresence.awaitForeground()
                val api=withContext(Dispatchers.IO){currentSocialClient()}
                if(api==null){contacts=null;note="Connecte-toi d’abord dans Accueil → Lounge.";break}
                contacts=api.call("f-state").rows("contacts").filter{it.str("kind")=="friend"}
                    .sortedBy{if(it.str("room").isNotEmpty() || it.flag("waiting"))0 else if(it.flag("online"))1 else 2}
            }catch(e:CancellationException){throw e}
            catch(e:Exception){contacts=null;note="Amis indisponibles. Nouvelle tentative automatique."}
            delay(8000)
        }
    }
    fun send(id:String,action:String,code:String=""){
        if(pending)return
        val api=currentSocialClient()?:return
        pending=true
        scope.launch{
            try{
                if(action=="join"){
                    check(free && api.repo.state.value.party==null && code.isNotBlank())
                    check(api.repo.join(code)==null)
                    back()
                }else{
                    api.call("f-"+action){put("id",id);if(code.isNotBlank())put("room",code)}
                    note=when(action){"offer"->"Invitation envoyée.";"knock"->"Demande envoyée.";else->"Séance mise à jour."}
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){note="Cette action n’est plus disponible."}
            finally{pending=false;revision++}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(free && canStart)Button("Créer une séance",Modifier.focusRequester(focus),true,click=start)
        else Button("Retour à la séance",Modifier.focusRequester(focus),click=back)
        if(free && !canStart)Label("Connecte-toi avec Google dans Lounge pour synchroniser la lecture.",14,pale)
        if(note.isNotBlank())Label(note,14,pink)
        if(contacts?.isEmpty()==true)Label("Ajoute tes amis dans Lounge pour les inviter ici.")
        contacts.orEmpty().forEach{friend->
            val id=friend.str("id")
            val invited=friend.str("room")
            val request=friend.flag("waiting") && !friend.flag("asked")
            key(id){
                Rule()
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Face(friend.str("portrait"),friend.str("name"),38,friend.flag("online"))
                    Column(Modifier.weight(1f)){
                        Short(friend.str("name"),16,Color.White)
                        Short(when{
                            invited.isNotBlank()->"T’invite à sa séance"
                            request->"Souhaite te rejoindre"
                            else->friend.str("title").ifBlank{if(friend.flag("online"))"En ligne" else "Hors ligne"}
                        },13,pale)
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    when{
                        invited.isNotBlank()->{
                            if(free)Button("Rejoindre",accent=true){send(id,"join",invited)}
                            Button("Décliner"){send(id,"door")}
                        }
                        friend.flag("offered") || friend.flag("asked")->Button("Annuler l’envoi"){send(id,"door")}
                        request->{
                            if(room.isNotBlank())Button("Accepter",accent=true){send(id,"door",room)}
                            Button("Refuser"){send(id,"door")}
                        }
                        room.isNotBlank()->Button("Inviter"){send(id,"offer",room)}
                        free && friend.flag("allowJoin") && friend.flag("online")->Button("Demander à rejoindre"){send(id,"knock")}
                    }
                }
            }
        }
    }
}

// A transient notice never takes the remote focus away from the player.
@Composable
internal fun PlayerInviteNotice(modifier:Modifier,obscured:Boolean){
    var message by remember{mutableStateOf("")}
    val hidden by rememberUpdatedState(obscured)
    LaunchedEffect(Unit){
        var seen=emptySet<String>()
        while(isActive){
            FriendPresence.awaitForeground()
            if(!hidden){
                try{
                    val api=withContext(Dispatchers.IO){currentSocialClient()} ?: return@LaunchedEffect
                    val pending=api.call("f-state").rows("contacts").filter{
                        it.str("kind")=="friend" && (it.str("room").isNotBlank() || (it.flag("waiting") && !it.flag("asked")))
                    }
                    val arrival=pending.firstOrNull{it.str("id")+it.str("room") !in seen}
                    seen=pending.map{it.str("id")+it.str("room")}.toSet()
                    if(arrival!=null && !hidden){
                        message=arrival.str("name").take(25)+if(arrival.str("room").isNotBlank())" t’invite en séance" else " souhaite te rejoindre"
                        delay(5500)
                        message=""
                    }
                }catch(e:CancellationException){throw e}
                catch(e:FriendError){if(e.status==401)return@LaunchedEffect}
                catch(_:Exception){delay(12000)}
            }
            delay(15000)
        }
    }
    if(message.isNotEmpty() && !obscured){
        Column(modifier.widthIn(max=300.dp).background(Color(0xE817121B),RoundedCornerShape(16.dp))
            .border(1.dp,pink.copy(.3f),RoundedCornerShape(16.dp)).padding(16.dp)){
            Short("Lounge · Amis",14,pink)
            Label(message,16,Color.White,true)
        }
    }
}
