package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.*
import com.nuvio.tv.ui.components.MokaFigure
import com.nuvio.tv.ui.components.MokaPose
import com.nuvio.tv.ui.components.mokaClock
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.profile.ProfileManager
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*

// Store only opaque device sessions in noBackupFilesDir. Never persist an ID token.
internal const val homeFile="lounge_home_v1"
internal object OpenHousehold { var pending by mutableStateOf(false) }
internal fun keyFile(folder:File,name:String):String=runCatching {
    File(folder,name).takeIf{it.isFile}?.readText().orEmpty()
}.getOrDefault("")


@Composable
internal fun TvSignIn(repo:PartyRepository,account:String,valid:()->Boolean,save:(String,String)->Unit,
                      legacy:(()->Unit)?=null,skip:(()->Unit)?=null,done:()->Unit){
    var phase by remember{mutableStateOf("welcome")}
    var device by remember{mutableStateOf("")}
    val focus=remember{FocusRequester()}
    LaunchedEffect(phase){
        if(phase=="check"){
            try{
                val client=FriendClient(friendDomain,device,valid,repo)
                check(client.call("f-enter").flag("ready"))
                val info=client.call("f-state")
                check(valid() && info.str("me").isNotBlank())
                save(friendStore(account),FriendAccess(device,info.flag("visible"),info.flag("sharing"),info.flag("recording"),true).encode())
                done()
            }catch(e:CancellationException){throw e}
            catch(e:Exception){phase="failed"}
        }else {withFrameNanos{};runCatching{focus.requestFocus()}}
    }
    if(legacy==null && phase=="welcome"){
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff0d0d11))){
            val stageWidth=minOf(maxWidth*.655f,maxHeight*1.80f)
            val stageHeight=stageWidth*.54f
            Box(Modifier.align(Alignment.CenterEnd).size(stageWidth,stageHeight)){
                Still("lounge-room",Modifier.matchParentSize())
                val wave by mokaClock(1500)
                MokaFigure(wave,MokaPose.WELCOME,Modifier.align(Alignment.TopCenter)
                    .padding(top=stageHeight*.135f).size(stageHeight*.32f))
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to Color(0xff0d0d11),.28f to Color.Transparent,1f to Color.Transparent)))
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color(0xff0d0d11),.16f to Color.Transparent,.80f to Color.Transparent,1f to Color(0xff0d0d11))))
            }
            Column(Modifier.align(Alignment.CenterStart).padding(start=maxWidth*.066f).width(maxWidth*.335f)
                .verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)){
                Label("Bienvenue dans Lounge",32,Color.White,true)
                Label("Retrouve tes amis, tes groupes et tes soirées sur grand écran.",18,pale)
                Spacer(Modifier.height(5.dp))
                Button("Continuer avec Google",Modifier.focusRequester(focus),true){device=deviceKey();phase="google"}
                Label("Utilise le même compte que sur ton PC.",14,pale)
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(Color(0xff0d0d11)).verticalScroll(rememberScrollState())
        .padding(horizontal=90.dp,vertical=22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        if(legacy!=null && phase=="welcome")com.nuvio.tv.ui.components.LoungeWordmark(pink,Modifier.width(150.dp))
        androidx.activity.compose.BackHandler(enabled=phase=="failed"){phase="welcome"}
        when(phase){
            "google"->GoogleLogin(remember(device){FriendClient(friendDomain,device,valid,repo)},{phase="check"},{phase="welcome"})
            "check"->VerificationHeader("finish","Ouverture du profil…")
            "failed"->{
                VerificationHeader("error","Connexion interrompue")
                Button("Réessayer",Modifier.focusRequester(focus),true){phase="check"}
                TextAction("Changer de compte"){phase="welcome"}
            }
            else->{
                VerificationHeader("intro","Ton cinéma chez toi.","Retrouve tes films, tes reprises et tes amis.",true){
                    Spacer(Modifier.height(8.dp))
                    Button("Continuer avec Google",Modifier.focusRequester(focus),true){device=deviceKey();phase="google"}
                    if(skip!=null){
                        Button("Continuer sans compte",click=skip)
                        Label("Sans compte, tout reste sur ce téléviseur, sans espace Lounge.",14,pale)
                    }
                    if(legacy!=null)TextAction("Migrer de Nuvio vers Lounge",action=legacy)
                }
            }
        }
    }
}

@Composable
internal fun LoungeWelcome(repo:PartyRepository,manager:ProfileManager,skip:()->Unit,legacy:()->Unit,enter:()->Unit){
    val folder=LocalContext.current.noBackupFilesDir
    val current by manager.activeProfileId.collectAsState()
    val account="local|"+current
    val scope=rememberCoroutineScope()
    key(account){
        TvSignIn(repo,account,{manager.activeProfileId.value==current},{k,v->File(folder,k).writeText(v)},legacy,skip){
            scope.launch{manager.setActiveProfile(current);enter()}
        }
    }
}
