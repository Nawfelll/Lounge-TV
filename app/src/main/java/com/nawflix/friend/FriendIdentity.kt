package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

private val automatic=Regex("^Cinéphile [A-HJ-NP-Z2-9]{4}$")
internal fun JsonObject.needsAlias() = str("tag").isNotBlank() && automatic.matches(str("me"))
internal fun cleanAlias(text:String)=text.trim().replace(Regex("\\s+")," ").take(24).dropLastWhile { it.isHighSurrogate() }
internal fun usableAlias(text:String):Boolean {
    val value=cleanAlias(text)
    return value.isNotBlank() && !automatic.matches(value) && !Regex("""[\p{C}\\]|://|[A-Za-z]:/""").containsMatchIn(value)
}
internal fun suggestedAlias(from:String):String {
    val first=listOf("Nova","Luna","Rio","Milo","Néo","Cosmo","Indie","Moka","Oscar","Akira","Kira","Atlas","Mira","Ezra","Jazz","Orion")
    val last=listOf("Scope","Reel","Club","Sky","Studio","Noir","Bloom","West","Pixel","Rush","Fox","Wave","Moon","Blues","Frost","Lane")
    val prefix=first.filterNot { from.startsWith(it,true) }.random()
    return prefix+last.random()
}

@Composable
internal fun AliasEditor(value:String,profileName:String,onChange:(String)->Unit) {
    val initial=cleanAlias(profileName).takeIf(::usableAlias).orEmpty()
    Entry(value,"Ton pseudo",24,onChange)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        QuietAction("Générer un pseudo",Icons.Outlined.Shuffle){onChange(suggestedAlias(value))}
        if(initial.isNotEmpty() && initial!=value)QuietAction("Nom du profil",Icons.Outlined.Undo){onChange(initial)}
    }
    if(!usableAlias(value))Label(if(automatic.matches(cleanAlias(value)))"Choisis un pseudo personnel." else "Entre un pseudo sans lien.",14,pink)
}

@Composable
internal fun FirstAlias(profileName:String,portrait:String,busy:Boolean,save:(String,String)->Unit){
    var draft by remember { mutableStateOf(cleanAlias(profileName).takeIf(::usableAlias) ?: suggestedAlias("")) }
    var digits by remember{mutableStateOf("")}
    Scene("blade-runner",if(LocalTv.current)404 else 460){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Face(portrait,draft,52)
            Box(Modifier.weight(1f)){Label("Choisis ton pseudo",if(LocalSmall.current)23 else 29,Color.White,true)}
        }
        Label("Tes amis verront ce nom sur PC et TV. Tu pourras le modifier dans Profil.",15,pale)
        Column(Modifier.widthIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            AliasEditor(draft,profileName){draft=it}
        }
        HashtagField(digits){digits=it}
        if(usableAlias(draft) && (digits.isEmpty() || digits.length==4))Button(if(busy)"Enregistrement…" else "Valider mon pseudo",accent=true,icon=Icons.Outlined.Check){
            if(!busy)save(cleanAlias(draft),digits)
        }
    }
}

@Composable
internal fun ProfileCover(info:JsonObject, title:String, portrait:String, subtitle:String, action:(@Composable ()->Unit)?=null){
    val favorites=info.picks()
    Scene(info.str("banner"),modifier=Modifier.frame(info.str("ornament")),height=if(favorites.isEmpty())148 else 174,compact=true){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(17.dp)){
            Face(portrait,title,if(LocalSmall.current)62 else 78,info.flag("visible")||info.flag("online"))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Short(title,if(LocalSmall.current)22 else 26)
                Short(subtitle,14,pale,false)
                action?.invoke()
            }
        }
        if(favorites.isNotEmpty())CreditRow(favorites)
    }
}

@Composable
internal fun InvitePage(tag:String,code:String,entry:String,change:(String)->Unit,send:()->Unit,create:()->Unit){
    var temp by remember { mutableStateOf(tag.isBlank()||code.startsWith("F")) }
    if(tag.isNotBlank()){
        Scene("interstellar",188) {
            Label("Ton identifiant",20,Color.White,true)
            InvitationCode(tag)
            Label("Partage-le avec un ami. Sa demande apparaîtra dans Amis.",14,pale)
        }
    }
    Column(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Label("Identifiant de ton ami",22,Color.White,true)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.weight(1f)){Entry(entry,"Pseudo#1234",48,change)}
            Button("Envoyer la demande",accent=true,icon=Icons.Outlined.PersonAdd,click=send)
        }
        val address=cleanAddress(entry)
        if(address.isNotEmpty() && address.equals(tag,true))Label("C’est ton identifiant. Demande le sien à ton ami.",14,pink)
        else if(address.isNotEmpty() && !isFriendAddress(address)) Label("Après le pseudo, ajoute # puis les quatre chiffres.",14)
        else if(address.isEmpty())Label("Tu peux aussi coller un ancien code ou une invitation temporaire.",14)
        Rule()
        if(tag.isNotBlank()) QuietAction("Invitation à usage unique",if(temp)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore){temp=!temp}
        if(temp){
            if(code.startsWith("F"))InvitationCode(code)
            Label("Ce code expire au bout de dix minutes. Tu choisiras ensuite d’accepter ou de refuser la demande.",14)
            Button(if(code.startsWith("F"))"Renouveler le code" else "Créer un code ami",click=create)
        }
    }
}

@Composable
internal fun HashtagField(digits:String,update:(String)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Label("Hashtag  #",15,pale,true)
        Box(Modifier.width(153.dp)){Entry(digits,"4 chiffres",4){update(it.filter{c->c in '0'..'9'})}}
        if(digits.isEmpty())Label("Automatique",13)
        else if(digits.length!=4)Label("4 chiffres requis",13,pink)
    }
}
