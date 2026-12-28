package com.nawflix.friend

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.components.*

internal fun verificationPose(stage:String)=when(stage){
    "confirm","choose","new","scan" -> MokaPose.VERIFY
    "done","verified","list" -> MokaPose.OK
    "error","conflict" -> MokaPose.OOPS
    "intro","offer","signin" -> MokaPose.WELCOME
    else -> MokaPose.BUSY
}

@Composable
internal fun VerificationHeader(stage:String,heading:String,detail:String="",large:Boolean=false,actions:@Composable ColumnScope.()->Unit={}){
    val pose=verificationPose(stage)
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val small=maxWidth<520.dp
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(if(small)4.dp else if(large)28.dp else 12.dp)){
            Crossfade(pose,modifier=Modifier.size(if(small)92.dp else if(large)236.dp else 106.dp)
                .semantics{contentDescription="Moka"},animationSpec=tween(165),label="Moka accompagne la connexion"){action->
                if(action==MokaPose.BUSY){
                    val tick by rememberInfiniteTransition(label="Vérification").animateFloat(
                        0f,5f,infiniteRepeatable(tween(5000,easing=LinearEasing)),label="Attente")
                    MokaFigure(tick,action,Modifier.fillMaxSize())
                }else{
                    val tick by mokaClock(1220)
                    MokaFigure(tick,action,Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Label(heading,if(small)21 else if(large)36 else 25,Color.White,true)
                if(detail.isNotBlank())Label(detail,if(small)14 else if(large)18 else 16,pale)
                actions()
            }
        }
    }
}
