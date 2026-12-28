package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*
import kotlinx.coroutines.launch

internal typealias FriendAction=(String,JsonObjectBuilder.()->Unit)->Unit

@Composable
internal fun SettingsPane(info:JsonObject, section:String, select:(String)->Unit,
                          ask:Boolean,changeAsk:()->Unit, code:String, settings:()->Unit, run:FriendAction, host:Boolean=false) {
    val items=linkedMapOf(
        "Confidentialité" to Icons.Outlined.Lock,"Historique et notes" to Icons.Outlined.History,
        "Compte" to Icons.Outlined.Devices)
    val narrow=LocalSmall.current
    val tag=info.str("tag")
    val address=info.address()

    val content:@Composable ColumnScope.()->Unit={
        when(section){
            "Confidentialité"->{
                val shown=info.flag("visible")
                val sharing=info.flag("sharing")
                Label("Ta présence",23,Color.White,true)
                Sheet{
                    Choice("Afficher ma présence",shown,"Tes amis peuvent voir quand tu es en ligne."){
                        run("privacy"){put("visible",!shown);put("sharing",false)}
                    }
                    if(shown){
                        Rule()
                        Choice("Afficher le titre en lecture",sharing,"Le titre disparaît dès que tu mets en pause ou quittes le lecteur."){
                            run("privacy"){put("visible",true);put("sharing",!sharing)}
                        }
                    }
                }
                Label("Avec tes amis",20,Color.White,true)
                Sheet{
                    Choice("Accepter les demandes de séance",info.flag("allowJoin"),"Quand tu es en ligne, tes amis peuvent demander à te rejoindre. Tu décides pour chaque invitation."){
                        run("permit"){put("enabled",!info.flag("allowJoin"))}
                    }
                    Rule()
                    Choice("Partager mon historique et mes notes",info.flag("published"),"Tes amis voient les titres déjà terminés et ceux à venir."){
                        run("share-history"){put("enabled",!info.flag("published"))}
                    }
                    if(info.flag("published")){
                        Rule()
                        Choice("Montrer mes notes immédiatement",info.flag("openScores"),"Si tu désactives cette option, chaque ami doit noter le titre pour voir ta note."){
                            run("open-scores"){put("enabled",!info.flag("openScores"))}
                        }
                    }
                }
            }
            "Historique et notes"->{
                Scene("interstellar",145,compact=true){
                    Label("Ton historique",25,Color.White,true)
                    Label(if(info.flag("published"))"Partagé avec tes amis" else "Visible par toi uniquement",15,pale)
                }
                Label("Lecture",20,Color.White,true)
                Sheet{
                    Choice("Enregistrer mes films et épisodes",info.flag("recording"),"Les titres terminés rejoignent ton historique. La durée de lecture reste privée."){
                        run("record"){put("enabled",!info.flag("recording"))}
                    }
                    Rule()
                    Choice("Noter les films pendant le générique",ask,"Noter un film l’ajoute à ton historique Lounge.",changeAsk)
                }
                QuietAction("Gérer le partage",Icons.Outlined.Lock){select("Confidentialité")}
            }
            else ->{
                var pending by remember{mutableStateOf("")}
                Label("Compte Google",22,Color.White,true)
                Label(if(host)"Hôte du foyer Lounge" else "Profil Lounge personnel",16,pink,true)
                if(pending=="logout"){
                    Label("Tu devras te reconnecter avec le même Google. Tes amis, tes notes et les autres profils restent en place.")
                    ConfirmActions("Déconnecter",{pending=""}){pending="";run("logout"){}}
                } else QuietAction("Déconnecter cet appareil",Icons.Outlined.Logout){pending="logout"}
                if(address.isNotBlank()) {
                    Sheet{
                        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Label("Mon identifiant Lounge",16,Color.White,true)
                            InvitationCode(address)
                            if(pending=="rotate"){
                                Label("L’ancien identifiant ne fonctionnera plus. Ta liste d’amis sera conservée.",14)
                                ConfirmActions("Changer d’identifiant",{pending=""}){pending="";run("rotate"){}}
                            }else QuietAction("Renouveler mon identifiant",Icons.Outlined.Refresh){pending="rotate"}
                        }
                    }
                }
                if(info.flag("linked")){
                    if(pending=="revoke"){
                        Label("Les autres appareils devront se reconnecter pour retrouver tes amis.",14)
                        ConfirmActions("Déconnecter",{pending=""}){pending="";run("revoke"){}}
                    } else QuietAction("Déconnecter les autres appareils",Icons.Outlined.Devices){pending="revoke"}
                }

                Rule()
                if(pending=="delete"){
                    Label("Supprimer ton profil Lounge sur tous tes appareils ? Tes amis, ton historique, tes notes et la copie de ta bibliothèque gardée sur le serveur seront effacés pour de bon. Ce qui est enregistré ici reste, et les autres membres du foyer ne perdent rien.",15,pink)
                    ConfirmActions("Supprimer définitivement",{pending=""}){pending="";run("delete"){}}
                }else QuietAction("Supprimer mon profil Lounge",Icons.Outlined.DeleteOutline){pending="delete"}
            }
        }
    }
    if(narrow){
        Strip(items.keys.toList(),section,select=select)
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
    }else{
        Row(Modifier.fillMaxWidth().padding(top=7.dp),horizontalArrangement=Arrangement.spacedBy(30.dp)){
            Column(Modifier.width(232.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                items.forEach{(title,icon)->
                    val active=title==section
                    val source=remember{MutableInteractionSource()}
                    val hover by source.collectIsHoveredAsState()
                    val focus by source.collectIsFocusedAsState()
                    val color=if(active)pink else if(focus||hover)Color.White else muted
                    Row(Modifier.fillMaxWidth().clip(field)
                        .background(if(active)pink.copy(.115f) else if(hover || focus)hairline else Color.Transparent)
                        .border(2.dp,if(focus)pink else Color.Transparent,field).semantics{selected=active}
                        .clickable(interactionSource=source,indication=null,role=Role.Tab){ select(title) }
                        .padding(horizontal=14.dp,vertical=15.dp),horizontalArrangement=Arrangement.spacedBy(13.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        Glyph(icon,20,color)
                        Short(title,15,color)
                    }
                }
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
        }
    }
}

@Composable
internal fun Sheet(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(surface,field).padding(7.dp),content=content)
}

@Composable
internal fun ConfirmActions(label:String,cancel:()->Unit,confirm:()->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Button("Annuler",click=cancel)
        Button(label,click=confirm)
    }
}

