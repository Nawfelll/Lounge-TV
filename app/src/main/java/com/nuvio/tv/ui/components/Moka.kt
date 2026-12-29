package com.nuvio.tv.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

enum class MokaPose { OPEN, TICKET, DRAW, WELCOME, VERIFY, BUSY, OK, OOPS, PROJECTION, GALA, SLEEP, POPCORN, USHER }
private val ink=Color(0xFF09090D)
internal fun stepAt(t:Float,a:Float,b:Float):Float{
    val x=((t-a)/(b-a)).coerceIn(0f,1f)
    return x*x*(3-2*x)
}
@Composable
fun mokaClock(ms:Int):State<Float>{
    val time=remember(ms){Animatable(0f)}
    LaunchedEffect(time){time.animateTo(ms/1000f,tween(ms,easing=LinearEasing))}
    return time.asState()
}

@Composable
fun MokaIntro(modifier:Modifier,onFinished:()->Unit={}){
    val finish by rememberUpdatedState(onFinished)
    var t by remember{mutableFloatStateOf(0f)}
    LaunchedEffect(Unit){
        // Use real frame time even when the TV shortens ordinary Compose animations.
        val start=withFrameNanos{it}
        do{
            val elapsedMs=withFrameNanos{(it-start)/1_000_000L}
            t=mokaIntroSeconds(elapsedMs)
        }while(elapsedMs<MOKA_RUN_MS)
        finish()
    }
    MokaOpening(t,modifier)
}

@Composable
fun MokaOpening(t:Float,modifier:Modifier){
    BoxWithConstraints(modifier.background(ink).semantics{contentDescription="Lounge"},contentAlignment=Alignment.Center){
        val unit=minOf(maxWidth/840,maxHeight/325)
        val reveal=stepAt(t,1.76f,2.29f)
        Canvas(Modifier.fillMaxSize()){
            val m=MokaStep(t,MokaPose.OPEN)
            val u=min(size.width/840f,size.height/325f)
            val k=u*1.57f
            translate(center.x-u*133f+k*m.groundX,center.y+u*66f){
                scale(k,k,Offset.Zero){ paintMoka(m) }
            }
            if(t<.18f)drawRect(ink,alpha=1f-stepAt(t,0f,.18f))
        }
        if(reveal>0f)LoungeLetters(Modifier.offset(x=unit*(68+19*(1-reveal))).height(unit*82).graphicsLayer{
            alpha=reveal;scaleX=.94f+.06f*reveal;scaleY=scaleX
        })
    }
}

@Composable
fun MokaFigure(t:Float,pose:MokaPose,modifier:Modifier){
    MokaFigure({t},pose,modifier)
}

@Composable
internal fun MokaFigure(time:()->Float,pose:MokaPose,modifier:Modifier){
    Canvas(modifier){
        val t=time()
        val m=MokaStep(t,pose)
        val k=min(size.width,size.height)/158f
        val shift=if(pose==MokaPose.WELCOME)stepAt(t,.05f,.38f)*k*12 else 0f
        translate(center.x-shift,center.y+42f*k){
            scale(k,k,Offset.Zero){paintMoka(m)}
        }
    }
}

@Composable
internal fun MokaProjector(modifier:Modifier){
    val loop=rememberInfiniteTransition(label="Projection")
    val angle=loop.animateFloat(0f,2*PI.toFloat(),infiniteRepeatable(tween(1380,easing=LinearEasing)),label="Bobines")
    Canvas(modifier){
        val k=min(size.width/208f,size.height/106f)
        translate(k*52f,k*99f){
            scale(k,k,Offset.Zero){paintMoka(MokaStep(angle.value,MokaPose.PROJECTION))}
        }
    }
}
