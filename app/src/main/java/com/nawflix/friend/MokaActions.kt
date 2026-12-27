package com.nawflix.friend

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.components.*
import kotlin.math.*

@Composable
internal fun TicketPunch(){
    val t by mokaClock(1520)
    if(t<1.52f)MokaFigure(t,MokaPose.TICKET,Modifier.size(94.dp).graphicsLayer{alpha=1-stepAt(t,1.2f,1.51f)})
}

@Composable
internal fun MakeRoom(names:List<String>,modifier:Modifier){
    var previous by remember{mutableStateOf(names)}
    var arrival by remember{mutableIntStateOf(0)}
    LaunchedEffect(names){
        if(names.any{it !in previous})arrival++
        previous=names
    }
    if(arrival>0)key(arrival){
        val t by mokaClock(1780)
        if(t<1.78f)MokaFigure(t,MokaPose.WELCOME,modifier.graphicsLayer{
            alpha=stepAt(t,0f,.16f)-stepAt(t,1.4f,1.77f)
        })
    }
}

@Composable
internal fun MokaDraw(choices:List<Pick>,winner:Pick,done:()->Unit){
    if(choices.size>2){
        val duration=2700
        val t by mokaClock(duration)
        val current=rememberUpdatedState(done)
        LaunchedEffect(Unit){kotlinx.coroutines.delay(duration.toLong());current.value()}
        val cards=remember(choices,winner){choices.filter{it!=winner}.shuffled().take(17)+winner}
        Box(Modifier.fillMaxWidth().height(270.dp).clipToBounds(),contentAlignment=Alignment.Center){
            val u=(t/2.24f).coerceIn(0f,1f)
            val index=(1f-(1-u)*(1-u))*cards.lastIndex
            cards.forEachIndexed{i,pick->
                val d=i-index
                if(abs(d)<3.7f)key(i){
                    Box(Modifier.offset(y=(-46).dp).graphicsLayer{
                        translationX=d*99.dp.toPx()
                        rotationZ=d*3
                        alpha=(1-abs(d)*.31f).coerceIn(0f,1f)
                        scaleX=1f-.1f*abs(d);scaleY=scaleX
                    }){TitleArt(pick.title,pick.id,86)}
                }
            }
            MokaFigure(t*.68f,MokaPose.DRAW,Modifier.align(Alignment.BottomCenter).size(145.dp))
        }
        return
    }
    val t by mokaClock(1890)
    LaunchedEffect(t>=1.88f){if(t>=1.88f)done()}
    DrawFrame(t,choices,winner)
}

@Composable
internal fun DrawFrame(t:Float,choices:List<Pick>,winner:Pick){
    val land=stepAt(t,1.18f,1.63f)
    Box(Modifier.fillMaxWidth().height(204.dp),contentAlignment=Alignment.Center){
        MokaFigure(t,MokaPose.DRAW,Modifier.offset(y=35.dp).size(174.dp))
        for((index,item) in choices.take(2).withIndex()){
            val sign=if(index==0)-1f else 1f
            val won=item.id.isNotBlank() && item.id==winner.id || winner.id.isBlank() && item.title==winner.title
            val sweep=((t-index*.23f).coerceIn(0f,1.18f)/1.18f)*2f
            val cycle=sweep-floor(sweep)
            val arc=4*cycle*(1-cycle)
            val x=(1-land)*sign*70*cos(sweep*PI).toFloat()+land*(if(won)4f else sign*120)
            val y=(1-land)*(28-arc*88)+land*(if(won)46 else 60)
            Box(Modifier.offset(x.dp,y.dp).graphicsLayer{
                rotationZ=sign*(12*cos(sweep*PI).toFloat())*(1-land)
                alpha=if(won)1f else 1-land
                scaleX=1-land*.2f;scaleY=scaleX
            }){TitleArt(item.title,item.id,41)}
        }
    }
}


@Composable
internal fun ShyMoka(content:@Composable ()->Unit){
    val source=remember{MutableInteractionSource()}
    val hovered by source.collectIsHoveredAsState()
    val hide by animateFloatAsState(if(hovered)1f else 0f,tween(if(hovered)210 else 390))
    Box(Modifier.clipToBounds().hoverable(source)){
        Box(Modifier.align(Alignment.TopEnd).padding(end=20.dp).size(58.dp,24.dp).clipToBounds()){
            MokaFigure(0f,MokaPose.OK,Modifier.align(Alignment.TopCenter).wrapContentSize(Alignment.TopCenter,unbounded=true)
                .offset(y=(-27+24*hide).dp).size(105.dp))
        }
        Box(Modifier.padding(top=24.dp)){content()}
    }
}
