package com.nuvio.tv.ui.components

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.*

internal const val MOKA_RUN_MS = 1500

// Keep the full choreography on its original 3.05 second timeline.
internal fun mokaIntroSeconds(elapsedMs:Long)=3.05f*(elapsedMs.coerceIn(0L,MOKA_RUN_MS.toLong()).toFloat()/MOKA_RUN_MS)

// Ground space for the walk. The sole stays fixed in world coordinates during stance.
// Across one beat the weight rolls from heel through the ankle and onto the toes.
private const val cadence = .355f
private const val pi = 3.14159265f
private val pinkFelt = Color(0xfff8cfdf)
private val welt = Color(0xffec9eb9)
private val cream = Color(0xfffff2e6)
private val dusk = Color(0xff09090d)
private val mauve = Color(0xffcc89a3)
private fun path(s:String) = PathParser().parsePathString(s).toPath()
private fun mix(a:Float,b:Float,f:Float) = a + (b-a)*f
private fun beat(x:Float,a:Float,b:Float,c:Float) = stepAt(x,a,b)-stepAt(x,b,c)
private fun stroke(w:Float)=Stroke(w,cap=StrokeCap.Round,join=StrokeJoin.Round)
private val seatArt by lazy { SEAT.split(" M").mapIndexed{i,s->path(if(i==0)s else "M"+s)} }
private val pillow by lazy { path("M3 42 C1 36 3 31 9 31 C15 30 17 36 17 42 C25 40 39 40 47 42 C47 34 51 30 56 31 C62 32 63 36 61 43 L59 51 Q58 55 54 55 Q32 57 10 55 Q5 55 4 50 Z") }
private val glint by lazy { path("M0 -9 Q1 -1.5 7 0 Q1 1 0 9 Q-1 1 -7 0 Q-1 -1 0 -9Z") }
private val heartCut by lazy { path("M0 5 C-1 4 -8 0 -6 -4 Q-4 -8 0 -4 Q4 -8 6 -4 C8 0 1 4 0 5Z") }

private fun contact(i:Int) = if(i>=4)16f else (i-3)*40f-16f

internal class MokaStep(t:Float, val action:MokaPose) {
    val walk = action==MokaPose.OPEN
    val time=t
    val u=if(walk)t/cadence-.4f else 5f
    val phase=u-floor(u)
    private val last=(u-3).coerceIn(0f,1f)
    val groundX=when{
        u<3 -> 40*(u-3)-36
        u<4 -> -36+last*(40+last*(8-12*last))
        else -> 0f
    }
    val turn=stepAt(u,2.95f,4.14f)
    val stride=1f-turn
    val sway=cos(pi*(u-.09f))*stride
    val lift=if(walk)beat(u,4.24f,4.81f,5.34f) else 0f
    val accent=if(walk)beat(u,4.15f,4.80f,5.42f) else 0f
    val settle=if(walk)beat(u,5.12f,5.49f,6.06f) else 0f
    val press=beat(phase,0f,.19f,.44f)*(1-stepAt(u,4.25f,4.47f)) + settle
    val push=beat(phase,.23f,.65f,1f)*(1-stepAt(u,3.54f,4.19f))
    val bob=6.1f*press-6.7f*push-4.1f*accent
    val hop=when(action){MokaPose.OPEN-> -13.6f*lift;MokaPose.OK-> -10*beat(t,.08f,.29f,.5f);else->0f}
    val present=if(walk)stepAt(u,4.28f,5.12f)-stepAt(u,6.52f,7.36f) else 0f
    val nod=when(action){
        MokaPose.PROJECTION, MokaPose.OOPS, MokaPose.BUSY, MokaPose.VERIFY->0f
        MokaPose.OPEN->beat(t,2.13f,2.27f,2.46f)
        MokaPose.TICKET->beat(t,.53f,.74f,.94f)
        else->beat(t,.41f,.57f,.73f)
    }
    val pat=if(action==MokaPose.WELCOME)beat(t,.32f,.48f,.64f)+beat(t,.64f,.8f,.99f) else 0f
    val pass=if(action==MokaPose.TICKET)stepAt(t,.05f,.52f) else 0f
    val torsoX=if(walk) 2.8f*beat(u,3.59f,4.17f,4.72f)-1.4f*accent else -2*pat
    val torsoY=-32f+bob+hop+pat*1.7f+if(action==MokaPose.DRAW)sin(t*12f)*2 else 0f
    val react=when(action){
        MokaPose.SLEEP->9f*stepAt(t,0f,.65f)
        MokaPose.GALA-> -5f*beat(t,.15f,.46f,.92f)
        MokaPose.OOPS-> -9f*stepAt(t,0f,.35f)+sin(31*t)*4*(1-stepAt(t,.1f,.52f))
        MokaPose.VERIFY-> 5f*stepAt(t,.05f,.43f)
        MokaPose.OK-> -7f*beat(t,.09f,.3f,.6f)
        MokaPose.BUSY-> 3f*sin(4*t)
        else->0f
    }
    val angle=react+5.1f*stride-4*sway+3.8f*nod-7.5f*accent-4*pat
    val sx=(1-.112f*stride)*(1+.082f*press-.035f*push-.035f*accent)
    val sy=1-.112f*press+.048f*push+.052f*accent
    val look=7.6f*stride+2.6f*present*(1-nod)

    fun foot(near:Boolean):ShoePose {
        val n=min(4,floor(u).toInt())
        val i=if((n%2!=0)==near)n else n-1
        val age=u-i
        val s=if(i>=3)0f else (age-1).coerceIn(0f,1f)
        val follow=stepAt(s,.03f,.95f)
        val x=mix(contact(i),contact(i+2),follow)-groundX
        val raised=sin(pi*s).coerceAtLeast(0f)
        val toeOff=if(i<3)beat(age,.83f,1.12f,1.73f) else 0f
        val heel=1-stepAt(age,.01f,.21f)+stepAt(s,.6f,.96f)
        val roll=32*toeOff-19*heel+(if(near)12 else -12)*accent
        val level=(if(near)0f else -2.7f*stride)+hop
        return ShoePose(x,level-13.6f*raised,roll,if(near)1-2*stepAt(u,2.19f,3.13f) else 1f,raised)
    }
}

internal data class ShoePose(val x:Float,val y:Float,val angle:Float,val facing:Float,val raised:Float) {
    val pivot=if(angle>0)12f else -7f
    private val rad=angle*pi/180
    val ankleX=x+pivot*(1-cos(rad))+9*sin(rad)
    val ankleY=y-pivot*sin(rad)-9*cos(rad)
}

private fun DrawScope.inked(p:Path,color:Color,width:Float=2.8f){
    drawPath(p,dusk,style=stroke(width))
    drawPath(p,color)
}

private fun DrawScope.boot(f:ShoePose,near:Boolean,turn:Float){
    translate(f.x,f.y){
        rotate(f.angle,Offset(f.pivot,0f)){
            val a=f.facing
            val l=-11f+3.3f*a
            val r=11f+3.3f*a
            val top=Path().apply{
                moveTo(l,-3f)
                cubicTo(l,-9f,l+1f,-12f,-5.5f,-12f)
                quadraticTo(-3f,-11f,0f,-11.8f)
                cubicTo(4f,-13f,r+1.2f,-11.3f,r,-3f)
                quadraticTo(r-.4f,0f,r-5f,0f)
                lineTo(l+4f,0f)
                quadraticTo(l-.2f,0f,l,-3f)
                close()
            }
            inked(top,if(near)cream else lerp(Color(0xfff6dce1),cream,turn),2.6f)
            drawLine(dusk,Offset(a*2.7f,-11.5f),Offset(a*1.1f,-9.6f),1.2f,StrokeCap.Round)
            drawLine(dusk,Offset(l+.15f,-2.85f),Offset(r-.15f,-2.85f),1.25f,StrokeCap.Round)
            drawLine(if(near)welt else lerp(mauve,welt,turn),Offset(l+2.1f,-1.3f),Offset(r-2.1f,-1.3f),1.55f,StrokeCap.Round)
        }
    }
}

private fun DrawScope.leg(m:MokaStep,near:Boolean){
    val f=m.foot(near)
    val sign=if(near)-1 else 1
    val hx=m.torsoX+sign*mix(2.4f,13.4f,m.turn)
    val hy=m.torsoY-4f
    val knee=1.6f+f.raised*14.8f+4*m.press+if(near)-3.4f*m.turn else 0f
    val p=Path().apply{
        moveTo(hx,hy)
        cubicTo(mix(hx,f.ankleX,.31f)+knee,mix(hy,f.ankleY,.42f)-4*f.raised,
            mix(hx,f.ankleX,.63f)+knee*.6f,mix(hy,f.ankleY,.64f)-2*f.raised,f.ankleX,f.ankleY)
    }
    drawPath(p,dusk,style=stroke(8.9f))
    drawPath(p,if(near)pinkFelt else lerp(mauve,pinkFelt,m.turn),style=stroke(5.9f))
    boot(f,near,m.turn)
}

// Shapes of the curled fist, the open palm and the little rolled cuff.
private val mitten by lazy { path("M-6 -3 Q-4 -8 2 -7 Q7 -7 8 -2 Q10 2 6 6 Q4 8 1 7 Q-2 8 -5 5 Q-8 3 -6 -3 Z") }
private val thumb by lazy { path("M2 -1 C-1 -3 1 -7 5 -6 C9 -5 9 -1 5 1") }
private val palm by lazy { path("M-6 2 C-9 -4 -8 -7 -5 -7 Q-3 -7 -2 -5 L-3 -12 Q-3 -16 0 -15 Q2 -15 2 -11 L3 -7 L5 -13 C6 -17 11 -15 10 -11 L8 -5 L11 -8 C14 -10 17 -6 14 -3 L9 3 Q7 7 0 7 Q-4 7 -6 2 Z") }

private fun DrawScope.glove(x:Float,y:Float,rotation:Float,side:Float,open:Boolean){
    translate(x,y){
        rotate(rotation,Offset.Zero){
            scale(side,1f,Offset.Zero){
                if(open){
                    inked(palm,cream)
                    drawPath(Path().apply{moveTo(-4f,-4f);quadraticTo(1f,-4f,2f,1f)},dusk,style=stroke(1.3f))
                }else{
                    inked(mitten,cream)
                    drawPath(thumb,dusk,style=stroke(1.35f))
                    drawPath(thumb,cream)
                    drawLine(dusk,Offset(-1f,7f),Offset(-.6f,4.2f),1.2f,StrokeCap.Round)
                    drawLine(dusk,Offset(3f,7f),Offset(3.6f,4.2f),1.2f,StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.arm(m:MokaStep,near:Boolean){
    val sign=if(near)-1f else 1f
    val walking=m.stride
    val glide=if((m.action==MokaPose.WELCOME || m.action==MokaPose.OK || m.action==MokaPose.VERIFY) && !near)stepAt(m.time,.08f,.36f) else 0f
    val show=if(near)0f else m.present
    val offer=if(near)0f else m.pass
    val lift=if(m.action==MokaPose.DRAW)13+sign*7*sin(m.time*11f) else 0f
    val swing=if(near)m.sway else -m.sway
    val high=abs(swing)
    val ax=sign*(26f-7*walking)
    val ay=-14f
    val turning=m.action==MokaPose.PROJECTION && !near
    val gx=if(turning)53f+9*cos(m.time) else sign*(37f-11*walking+5*m.accent+7*show+10*glide+offer*3)+23*swing
    val gy=if(turning)-8f+9*sin(m.time) else -1f - high*high*(if(near && swing>0)9 else 15) - show*25 - 22*m.accent - lift - 21*glide + 9*m.pat*glide - offer*7 - m.press*4
    val midX=mix(ax,gx,.46f)+sign*(9-abs(swing)*3+3*m.accent)
    val midY=mix(ay,gy,.6f)+6+high*5
    fun curve(p:Float)=Offset(ax*(1-p)*(1-p)+2*midX*p*(1-p)+gx*p*p,ay*(1-p)*(1-p)+2*midY*p*(1-p)+gy*p*p)
    val limb=Path().apply{moveTo(ax,ay);quadraticTo(midX,midY,gx,gy)}
    drawPath(limb,dusk,style=stroke(8.7f))
    drawPath(limb,if(near)pinkFelt else lerp(pinkFelt,mauve,walking),style=stroke(5.5f))
    val wrist=curve(.73f)
    val angle=atan2(gy-midY,gx-midX)*180/pi
    rotate(angle,wrist){
        drawRoundRect(dusk,wrist-Offset(3.7f,6.6f),Size(7.4f,13.2f),CornerRadius(3.7f))
        drawRoundRect(cream,wrist-Offset(2.4f,5.25f),Size(4.8f,10.5f),CornerRadius(2.4f))
    }
    val wave=show+glide
    glove(gx,gy,sign*(-16+23*wave)+swing*17+10*m.pat,sign,wave>.45f)
}

private fun DrawScope.cushion(m:MokaStep) {
    // The face moves around the rounded back before the front cushion turns.
    scale(m.sx,m.sy,Offset.Zero){
        translate(-32f,-56f){
            translate(-2.2f*m.stride,0f){
                inked(seatArt[0],pinkFelt,2f)
                translate(m.look,0f){
                    val blink=if(m.action==MokaPose.SLEEP)1f else if(m.walk)beat(m.time,.987f,1.04f,1.11f) else if(m.action==MokaPose.BUSY)beat(m.time,.88f,.95f,1.05f) else 0f
                    val eyeOpenness=1-.93f*blink
                    scale(1f,eyeOpenness,Offset(20f,24.5f)){drawPath(seatArt[1],dusk)}
                    translate(-3f*m.stride,0f){
                        if(m.nod<.52f)scale(1f-.19f*m.stride,eyeOpenness*(1-m.nod),Offset(43f,24.5f)){drawPath(seatArt[2],dusk)}
                        else drawPath(Path().apply{moveTo(39.8f,25f);quadraticTo(43f,20.5f,46.6f,25f)},dusk,style=stroke(2.4f))
                    }
                    if(m.action==MokaPose.OOPS){
                        drawPath(Path().apply{moveTo(27f,31f);quadraticTo(32f,26f,37f,31f)},dusk,style=stroke(3f))
                        drawLine(dusk,Offset(17f,17f),Offset(22f,15f),1.9f,StrokeCap.Round)
                        drawLine(dusk,Offset(41f,15f),Offset(46f,17f),1.9f,StrokeCap.Round)
                    }else translate(-1.3f*m.stride,0f){scale(1f,1+.28f*m.nod,Offset(32f,30f)){drawPath(seatArt[3],dusk)}}
                }
            }
            inked(pillow,pinkFelt,2.1f)
        }
    }
}

private fun DrawScope.punchTicket(m:MokaStep) {
    val hit=beat(m.time,.49f,.65f,.91f)
    translate(14f+16*m.pass,m.torsoY-6f-9*m.pass){
        rotate(-10f+6*hit,Offset.Zero){
            drawRoundRect(dusk,Offset(-22f,-13f),Size(44f,26f),CornerRadius(4f))
            drawRoundRect(cream,Offset(-20f,-11f),Size(40f,22f),CornerRadius(3f))
            drawCircle(dusk,2.85f,Offset(20f,0f))
            drawCircle(dusk,2.85f,Offset(-20f,0f))
            if(m.time>.60f)drawPath(heartCut,dusk)
            if(hit>.01f)translate(2f+8*hit,-15*hit){scale(hit,hit,Offset.Zero){drawPath(heartCut,pinkFelt)}}
        }
    }
}

internal fun DrawScope.paintMoka(m:MokaStep){
    val shadowWidth=44-9*m.lift
    scale(1f,.113f,Offset.Zero){
        drawCircle(Brush.radialGradient(listOf(pinkFelt.copy(alpha=.21f-.11f*m.lift),pinkFelt.copy(alpha=.07f),Color.Transparent),Offset.Zero,shadowWidth),shadowWidth,Offset.Zero)
    }
    if(m.action==MokaPose.PROJECTION)projector(m.time)
    leg(m,false)
    leg(m,true)
    translate(m.torsoX,m.torsoY){
        rotate(m.angle,Offset(0f,-13f)){
            arm(m,false)
            cushion(m)
            if(m.action==MokaPose.GALA){
                inked(path("M-28 -13 Q-20 -17 -11 -12 L0 -5 L11 -12 Q20 -17 28 -13 L26 -3 Q0 4 -26 -3 Z"),Color(0xff211c25),1.6f)
                drawPath(path("M-9 -14 L0 -10 L9 -14 L9 -5 L0 -9 L-9 -5 Z"),Color(0xffffcc83))
                drawCircle(cream,2.1f,Offset(0f,-10f))
            }
            arm(m,true)
        }
    }
    if(m.action==MokaPose.TICKET)punchTicket(m)
    if(m.action==MokaPose.SLEEP){
        for(i in 0..1)translate(23f+10*i,-83f-9*i-4*m.time){
            drawPath(path("M0 0 H7 L0 7 H7"),cream,style=stroke(1.7f))
        }
    }
    if(m.action==MokaPose.GALA){
        val opening=stepAt(m.time,.22f,.75f)
        translate(36f,-33f-opening*8f){
            drawRoundRect(cream,Offset(-14f,-8f),Size(28f,17f),CornerRadius(2f))
            drawPath(Path().apply{moveTo(-14f,-8f);lineTo(0f,2f-opening*21f);lineTo(14f,-8f);close()},Color(0xffffcc83))
            drawCircle(dusk,1.8f,Offset.Zero)
        }
    }
    if(m.action==MokaPose.POPCORN){
        translate(-33f,-36f){
            inked(path("M-11 -7 H11 L8 11 H-8 Z"),cream,1.5f)
            for(x in -1..1)drawLine(Color(0xffd35466),Offset(x*6f,-6f),Offset(x*4.5f,10f),3f)
            for(i in 0..5)drawCircle(Color(0xffffdc94),4.3f,Offset(i*3.4f-8f,-8f-(i%2)*3))
            val u=stepAt(m.time,.18f,.95f)
            if(u<1)drawCircle(cream,3.8f,Offset(32*u,-11-12*u-24*sin(u*pi)))
        }
    }
    if(m.action==MokaPose.USHER){
        rotate(-12f+24f*stepAt(m.time,0f,1.1f),Offset(39f,-35f)){
            drawPath(path("M45 -39 L83 -53 L83 -17 L45 -31 Z"),Brush.horizontalGradient(listOf(cream.copy(.62f),Color.Transparent),45f,83f))
            drawRoundRect(dusk,Offset(33f,-39f),Size(13f,8f),CornerRadius(2f))
            drawCircle(cream,4f,Offset(46f,-35f))
        }
    }
    if(m.action==MokaPose.OK || m.action==MokaPose.VERIFY || m.action==MokaPose.OOPS || m.action==MokaPose.BUSY){
        val show=stepAt(m.time,.04f,.31f)+.12f*beat(m.time,.14f,.29f,.46f)
        translate(44f,-87f){
            scale(show,show,Offset.Zero){
                when(m.action){
                    MokaPose.OK->{
                        drawCircle(Color(0xffa3e6bf),14f,Offset.Zero)
                        drawPath(Path().apply{moveTo(-6f,0f);lineTo(-1.6f,4.7f);lineTo(6.7f,-5f)},dusk,style=stroke(3.2f))
                    }
                    MokaPose.OOPS->{
                        drawCircle(cream,13f,Offset.Zero)
                        drawLine(dusk,Offset(0f,-6f),Offset(0f,1f),3f,StrokeCap.Round)
                        drawCircle(dusk,1.8f,Offset(0f,6f))
                    }
                    MokaPose.VERIFY->{
                        drawRoundRect(pinkFelt,Offset(-17f,-11f),Size(34f,22f),CornerRadius(7f))
                        for(i in -1..1)drawCircle(dusk,2.4f,Offset(i*8f,0f))
                    }
                    else->rotate(m.time*216,Offset.Zero){
                        drawArc(cream,15f,260f,false,Offset(-9f,-9f),Size(18f,18f),style=stroke(3.6f))
                    }
                }
            }
        }
    }
    if(m.walk && m.nod>0f)translate(33f,-78f){
        scale(m.nod,m.nod,Offset.Zero){drawPath(glint,pinkFelt)}
    }
}


private fun DrawScope.projector(angle:Float){
    val beam=Path().apply{
        moveTo(102f,-48f);lineTo(154f,-84f);lineTo(154f,-3f);lineTo(102f,-36f);close()
    }
    drawPath(beam,Brush.horizontalGradient(listOf(cream.copy(.56f),Color.Transparent),102f,154f))
    for(x in listOf(58f,82f)){
        val tip=Offset(if(x<70)49f else 91f,-1f)
        drawLine(dusk,Offset(x,-26f),tip,8f,StrokeCap.Round)
        drawLine(mauve,Offset(x,-26f),tip,4f,StrokeCap.Round)
    }
    drawRoundRect(dusk,Offset(44f,-63f),Size(53f,42f),CornerRadius(9f))
    drawRoundRect(welt,Offset(47f,-60f),Size(47f,36f),CornerRadius(6f))
    drawRoundRect(dusk,Offset(68f,-50f),Size(20f,17f),CornerRadius(4f))
    for(x in 73..83 step 5)drawLine(pinkFelt,Offset(x.toFloat(),-46f),Offset(x.toFloat(),-37f),2f)
    drawRoundRect(dusk,Offset(91f,-54f),Size(14f,24f),CornerRadius(4f))
    drawRoundRect(cream,Offset(95f,-51f),Size(7f,18f),CornerRadius(2f))
    for(x in listOf(55f,84f)){
        val center=Offset(x,-72f)
        drawCircle(dusk,15f,center)
        drawCircle(cream,12f,center)
        drawCircle(mauve,2f,center)
        repeat(5){
            val a=angle+it*2*pi/5
            drawCircle(dusk,3.2f,center+Offset(cos(a),sin(a))*7.5f)
        }
    }
    val hub=Offset(53f,-40f)
    drawCircle(dusk,5f,hub)
    drawLine(dusk,hub,hub+Offset(cos(angle),sin(angle))*9f,5f)
}
