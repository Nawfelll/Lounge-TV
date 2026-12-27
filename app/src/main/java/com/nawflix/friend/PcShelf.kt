package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.screens.party.FriendArtViewModel
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal val LocalPcSource=staticCompositionLocalOf<FriendArtViewModel?>{null}
internal val LocalPcDetails=staticCompositionLocalOf<(String,String)->Unit>{{_,_->}}

@Composable
internal fun PcShelf(client:FriendClient,valid:()->Boolean,back:()->Unit){
    val source=LocalPcSource.current?:return
    val details=LocalPcDetails.current
    var revision by remember{mutableIntStateOf(0)}
    var section by remember{mutableStateOf("Bibliothèque")}
    var page by remember{mutableIntStateOf(0)}
    var shelf by remember{mutableStateOf<TvShelf?>(null)}
    var message by remember{mutableStateOf("")}
    var action by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val scroll=LocalLoungeScroll.current
    LaunchedEffect(section,page){scroll?.scrollTo(0)}
    LaunchedEffect(revision){
        shelf=null;message="Ouverture de la sauvegarde du PC…"
        try{
            val data=client.readShelf()
            if(valid()){
                shelf=data
                message=if(data==null)"Aucune sauvegarde disponible. Connecte ce compte sur ton PC et sauvegarde ton profil." else ""
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){message="Sauvegarde indisponible. Tes données sur la TV restent en place."}
    }
    fun install(block:suspend ()->String){
        if(busy || !valid())return
        busy=true
        scope.launch{
            try{check(valid());action=block()}
            catch(e:CancellationException){throw e}
            catch(e:Exception){action="Impossible d’ajouter cet élément."}
            finally{busy=false}
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        QuietAction("Profil",Icons.Outlined.ArrowBack,action=back)
        Spacer(Modifier.weight(1f))
        Label("Mon PC",21,pink,true)
        Spacer(Modifier.weight(1f))
        QuietAction("Actualiser",Icons.Outlined.Refresh){if(!busy){revision++;page=0;action=""}}
    }
    if(message.isNotEmpty())Label(message,15,pale)
    val data=shelf?:return
    Strip(listOf("Bibliothèque","En cours","Déjà vus","Extensions"),section){
        section=it;page=0;action=""
    }
    if(action.isNotBlank())Label(action,14,pink)
    when(section){
        "Extensions"->{
            Label("Sélectionne une extension HTTPS pour l’ajouter à ce profil TV. Son adresse privée reste masquée.",15,pale)
            if(data.addons.isEmpty())Label("Aucune extension compatible dans la sauvegarde.")
            data.addons.forEachIndexed{i,url->
                QuietAction("Ajouter · "+java.net.URI(url).host+"  ·  "+(i+1),Icons.Outlined.Add){
                    install{
                        if(source.addons.addAddon(url))"Extension ajoutée à ce profil."
                        else "Extension déjà installée ou gérée par le profil principal."
                    }
                }
            }
        }
        else->{
            val list=when(section){"Bibliothèque"->data.library;"En cours"->data.progress;else->data.watched}
            if(list.isEmpty())Label("Aucun titre dans cette partie de la sauvegarde.")
            if(list.size>10)Row(horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
                if(page>0)QuietAction("Précédent"){page--}
                Label("Page "+(page+1)+" / "+((list.size+9)/10),14)
                if((page+1)*10<list.size)QuietAction("Suivant"){page++}
            }
            list.drop(page*10).take(10).forEach{item->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                    TitleArt(item.name,item.id.takeIf{it.startsWith("tt")}.orEmpty(),47)
                    Column(Modifier.weight(1f)){
                        Short(item.name,18,Color.White)
                        if(item.detail.isNotBlank())Short(item.detail,14,pale)
                    }
                    QuietAction("Voir la fiche",Icons.Outlined.ChevronRight){if(valid())details(item.id,item.type)}
                }
            }
        }
    }
}
