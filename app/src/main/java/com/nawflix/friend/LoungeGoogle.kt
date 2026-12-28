package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

// Only the random challenge reaches the browser. The device token and Nuvio session stay here.
@Composable
internal fun GoogleLogin(client:FriendClient, complete:()->Unit, cancel:()->Unit) {
    var ticket by remember { mutableStateOf("") }
    var step by remember { mutableStateOf("start") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf(false) }
    LaunchedEffect(step) {
        try {
            when(step) {
                "start" -> {
                    val reply=client.call("f-google-open")
                    ticket=reply.str("ticket").also { require(it.matches(Regex("[a-f0-9]{64}"))) }
                    step="scan"
                }
                "scan" -> while(isActive) {
                    delay(3000)
                    val state=client.call("f-google-wait"){put("ticket",ticket)}
                    if(state.flag("ready")){
                        code=state.str("code").also { require(it.matches(Regex("[0-9]{6}"))) }
                        fresh=state.flag("fresh")
                        step="confirm"
                        break
                    }
                }
                "finish" -> {
                    val done=client.call("f-google-finish"){
                        put("ticket",ticket); put("code",code);put("create",fresh)
                    }
                    require(done.flag("done"))
                    step="verified"
                }
                "verified" -> { delay(820); complete() }
                "cancel" -> {
                    if(ticket.isNotBlank())runCatching { client.call("f-google-cancel"){put("ticket",ticket)} }
                    cancel()
                }
            }
        } catch(e:CancellationException){throw e}
        catch(e:Exception) {
            error=when((e as? FriendError)?.status){
                410->"La demande a expiré. Recommence pour obtenir un nouveau lien."
                409->"Ce compte est déjà lié à un autre profil. Aucun profil n’a été fusionné."
                403->"Le compte choisi ne correspond pas au foyer actuel."
                429->"Attends une minute avant de recommencer."
                501->"La connexion Google n’est pas encore activée sur le serveur Lounge."
                else->"Impossible de confirmer la connexion. Vérifie le réseau et réessaie."
            }
            step="error"
        }
    }
    val actionFocus=remember{FocusRequester()}
    LaunchedEffect(step){
        if(step in listOf("scan","confirm","error")){
            withFrameNanos{}
            runCatching{actionFocus.requestFocus()}
        }
    }
    androidx.activity.compose.BackHandler { if(step!="finish" && step!="verified")step="cancel" }
    Column(Modifier.fillMaxWidth().padding(vertical=2.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        val heading=when(step){
            "verified"->"Google a confirmé ton identité"
            "error"->"La connexion n’a pas abouti"
            "confirm"->"Compare les deux codes"
            "finish"->"Vérification du compte…"
            else->"Continuer avec Google"
        }
        VerificationHeader(step,heading,when(step){
            "scan"->"Le QR code expire dans 5 minutes."
            "confirm"->"Confirme uniquement si ces six chiffres sont identiques dans ton navigateur."
            "verified"->"Vérification terminée."
            "error"->error
            else->""
        })
        when(step) {
            "scan" -> {
                val url="https://nawflix-duo."+friendDomain+".workers.dev/google#"+ticket
                GoogleAccessLink(url)

            }
            "confirm" -> {
                Label(code.chunked(3).joinToString("  "),36,pink,true)
                if(fresh) Label("Ce compte Google n’a pas encore de Lounge. Vérifie que tu as choisi la bonne adresse.",15,pale)
                Button(if(fresh)"Créer mon profil Lounge" else "Ouvrir mon profil",Modifier.focusRequester(actionFocus),accent=true){step="finish"}
            }
            "error","verified" -> Unit
            else -> Label("Connexion en cours…")
        }
        if(step!="finish" && step!="cancel" && step!="verified")Button(if(step=="error")"Retour" else "Annuler",if(step=="confirm")Modifier else Modifier.focusRequester(actionFocus)){step="cancel"}
    }
}

