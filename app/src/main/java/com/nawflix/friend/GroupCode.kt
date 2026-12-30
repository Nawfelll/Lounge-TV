package com.nawflix.friend

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonObject

/** A group code starts with G. It only lets someone ask: the host still decides. */
internal fun groupCode(raw:String)=raw.uppercase().filter{it in 'A'..'Z' || it in '0'..'9'}.take(8)
internal fun isGroupCode(code:String)=Regex("^G[A-HJ-NP-Z2-9]{7}$").matches(code)

internal fun groupError(action:String,error:Exception):String{
    val failure=error as? FriendError
    return when{
        action=="pick" && failure?.status in 400..499->"Vérifie le titre. Il est peut-être déjà dans la liste."
        action=="ask-group" && failure?.status==410->"Ce code n’existe pas ou a été remplacé. Demande le nouveau à l’hôte."
        action=="ask-group" && failure?.status==422->"Trop de demandes en attente. Réessaie plus tard."
        action=="grant-ask" && failure?.status==422->"Le groupe est complet."
        action in listOf("grant-ask","drop-ask") && failure?.status==409->"Cette demande n’est plus en attente."
        action=="befriend" && failure?.status==422->"Une de vos listes d’amis est pleine."
        else->failure?.reason?:"Actualise le groupe."
    }
}

@Composable
internal fun JoinWithCode(busy:Boolean,send:(String)->Unit){
    var code by remember{mutableStateOf("")}
    Column(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Label("Rejoindre avec un code",18,Color.White,true)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.weight(1f)){Entry(code,"Code du groupe",12){code=groupCode(it)}}
            if(isGroupCode(code))Button("Demander à rejoindre",accent=true,icon=Icons.Outlined.GroupAdd){if(!busy)send(code)}
        }
        Label(if(code.length==8 && !isGroupCode(code))"Vérifie le code : il commence par G." else "L’hôte du groupe reçoit ta demande et peut l’accepter.",14)
    }
}

@Composable
internal fun AskedGroups(rows:List<JsonObject>,cancel:(String)->Unit){
    rows.forEach{ask->
        Row(Modifier.fillMaxWidth().background(surface,field).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Glyph(Icons.Outlined.HourglassEmpty,20,muted)
            Column(Modifier.weight(1f)){
                Short(ask.str("name"),16)
                Short("En attente de l’accord de "+ask.str("owner"),14,muted,false)
            }
            TextAction("Annuler la demande"){cancel(ask.str("id"))}
        }
    }
}

@Composable
internal fun GroupRequests(rows:List<JsonObject>,accept:(String)->Unit,refuse:(String)->Unit){
    if(rows.isEmpty())return
    Section("Demandes pour rejoindre")
    rows.forEach{ask->
        val id=ask.str("id")
        key(id){
            Row(Modifier.fillMaxWidth().background(surface,field).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Face(ask.str("portrait"),ask.str("name"),38)
                Box(Modifier.weight(1f)){Short(ask.str("name"))}
                Button("Accepter",accent=true){accept(id)}
                Button("Refuser"){refuse(id)}
            }
        }
    }
}

@Composable
internal fun GroupCodeCard(code:String,host:Boolean,change:(Boolean)->Unit){
    if(code.isBlank() && !host)return
    LoungeBubble{
        Label("Code du groupe",18,Color.White,true)
        if(code.isBlank()){
            Label("Partage un code pour qu’on puisse demander à rejoindre le groupe. Tu acceptes ou refuses chaque demande.",14)
            Button("Créer un code",accent=true,icon=Icons.Outlined.Key){change(true)}
        }else{
            InvitationCode(code)
            Label(if(host)"Chaque personne qui l’utilise t’envoie une demande. Changer le code annule l’ancien." else "Partage-le : l’hôte accepte ou refuse chaque demande.",14)
            if(host)Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                QuietAction("Changer le code",Icons.Outlined.Refresh){change(true)}
                QuietAction("Désactiver le code",Icons.Outlined.Block){change(false)}
            }
        }
    }
}

/** What a member can do about another one. An empty reference means an older service: nothing is offered. */
@Composable
internal fun MemberFriendship(member:JsonObject,add:(String)->Unit){
    val ref=member.str("ref")
    when{
        member.flag("self")->Short("Toi",14,muted)
        !member.flag("accepted") || ref.isBlank()->Unit
        member.str("relation")=="friend"->Short("Ami",14,muted)
        member.str("relation")=="sent"->Short("Demande envoyée",14,muted)
        member.str("relation")=="request"->Button("Accepter en ami",accent=true,icon=Icons.Outlined.PersonAdd){add(ref)}
        else->Button("Ajouter en ami",icon=Icons.Outlined.PersonAdd){add(ref)}
    }
}
