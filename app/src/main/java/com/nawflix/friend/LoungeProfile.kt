package com.nawflix.friend

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

@Composable
internal fun SharingNotice(){
    Label("Sur les nouveaux profils, tes amis voient ta présence, le titre en cours, ton historique et tes notes. Tu peux modifier le partage dans Confidentialité.",14,pale)
}

private val sections=listOf("Amis","Groupes","Soirée","Activité","Profil")

@Composable
internal fun LoungeTabs(current:String,info:JsonObject,party:(()->Unit)?,open:(String)->Unit){
    val entry=remember{FocusRequester()}
    LaunchedEffect(Unit){
        withFrameNanos{}
        runCatching{entry.requestFocus()}
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val compact=maxWidth<870.dp
        val wrapped=maxWidth<560.dp
        val textSize=if(compact)16 else 19
        val tabs:@Composable RowScope.(List<String>)->Unit={titles->
            titles.forEach{title->
                if(title=="Profil" && !wrapped){
                    var togetherFocused by remember{mutableStateOf(false)}
                    Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd){
                        if(togetherFocused)Short("Together",14,pink)
                    }
                    if(party!=null)Box(Modifier.onFocusChanged{togetherFocused=it.hasFocus}){
                        IconAction("Lounge Together",Icons.Outlined.LiveTv){party()}
                    }
                }
                val chosen=title==current
                val source=remember{MutableInteractionSource()}
                val hover by source.collectIsHoveredAsState()
                val focus by source.collectIsFocusedAsState()
                val tint by animateColorAsState(when{chosen->pink;hover||focus->Color.White;else->Color(0xFFBFBDC6)},tween(140))
                val width by animateFloatAsState(if(chosen).72f else if(hover).3f else 0f,tween(190))
                Column((if(title=="Amis")Modifier.focusRequester(entry) else Modifier).width(IntrinsicSize.Max).clip(RoundedCornerShape(9.dp))
                    .border(1.dp,if(focus)pink else Color.Transparent,RoundedCornerShape(9.dp))
                    .background(if(focus)pink.copy(.14f) else Color.Transparent).semantics{selected=chosen}.clickable(interactionSource=source,indication=null,role=Role.Tab){open(title)},
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Row(Modifier.height(if(compact)44.dp else 50.dp).padding(horizontal=if(compact)3.dp else 6.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        if(title=="Profil"){
                            Box(Modifier.border(1.5.dp,if(chosen)pink else Color.Transparent,CircleShape).padding(3.dp)){
                                Face(info.str("portrait"),info.str("me"),if(compact)23 else 28)
                            }
                        }
                        BasicText(title,maxLines=1,softWrap=false,style=TextStyle(
                            fontFamily=MaterialTheme.typography.titleLarge.fontFamily,fontSize=textSize.sp,
                            fontWeight=if(chosen)FontWeight.Bold else FontWeight.Medium,letterSpacing=(-.3).sp,color=tint))
                        val asks=info.str("groupAsks").toIntOrNull()?:0
                        if(title=="Groupes" && asks>0)Box(Modifier.semantics(mergeDescendants=true){contentDescription="$asks demandes à traiter"}
                            .background(pink,CircleShape).padding(horizontal=7.dp,vertical=1.dp)){Short(asks.toString(),12,night)}
                    }
                    Spacer(Modifier.fillMaxWidth(width).height(3.dp).background(if(chosen)pink else muted,CircleShape))
                }
            }
        }
        Column(Modifier.fillMaxWidth().selectableGroup()){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(if(compact)8.dp else 20.dp)){
                tabs(if(wrapped)sections.take(3) else sections)
            }
            if(wrapped)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){tabs(sections.takeLast(2))}
            Rule()
        }
    }
}

@Composable
internal fun LoungeProfile(info:JsonObject,profileName:String,run:FriendAction,history:()->Unit={},portrait:()->Unit){
    val suffix=info.address().substringAfterLast('#',"")
    var digits by remember(suffix){mutableStateOf(suffix)}
    var editing by remember(info.address()){mutableStateOf(false)}
    var name by remember(info.str("me")){mutableStateOf(info.str("me"))}
    SavedCard("Profil-Lounge","Enregistrer ma carte"){
        ProfileCover(info,info.str("me"),info.str("portrait"),info.address())
    }
    androidx.activity.compose.BackHandler(enabled=editing){editing=false}
    if(editing){
        AliasEditor(name,profileName){name=it}
        HashtagField(digits){digits=it}
        Row(horizontalArrangement=Arrangement.spacedBy(14.dp)){
            if(usableAlias(name) && digits.length==4)Button("Enregistrer",accent=true){
                run("profile"){put("name",cleanAlias(name));put("digits",digits);put("avatar",info.str("portrait"))}
                editing=false
            }
            TextAction("Annuler"){editing=false}
        }
    }else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
        QuietAction("Mon historique",Icons.Outlined.History,action=history)
        QuietAction("Modifier mon pseudo",Icons.Outlined.Edit){editing=true}
        QuietAction("Portrait",Icons.Outlined.Person,action=portrait)
    }
}
