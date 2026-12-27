package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import kotlinx.serialization.json.*
import kotlin.math.*

@Composable
internal fun MarqueeTitle(title:String,imdb:String,small:Boolean){
    var loaded by remember(imdb){mutableStateOf(false)}
    if(posterUrl(imdb)!=null)AsyncImage("https://images.metahub.space/logo/medium/"+imdb+"/img",title,
        Modifier.fillMaxSize(),contentScale=ContentScale.Fit,onSuccess={loaded=true},onError={loaded=false})
        if(!loaded)BasicText(title.uppercase(java.util.Locale.FRENCH),maxLines=1,overflow=TextOverflow.Ellipsis,style=TextStyle(
        color=Color(0xffffecd5),fontWeight=FontWeight.Bold,fontSize=(if(small)16 else 22).sp,letterSpacing=1.6.sp,
        shadow=Shadow(Color.Black,Offset(0f,2f),5f)))

}

@Composable
private fun SetPiece(modifier:Modifier,content:@Composable BoxScope.()->Unit){
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xff150f15)),contentAlignment=Alignment.Center){
        Canvas(Modifier.matchParentSize()){
            val w=size.width
            val h=size.height
            drawRect(Brush.radialGradient(listOf(Color(0xff6a3237),Color(0xff20141e),Color(0xff0d090f)),Offset(w*.5f,h*.1f),w*.58f))
            for(i in 0..12){
                val x=w*i/12
                drawLine(Color.Black.copy(.18f),Offset(x,0f),Offset(x,h),2f)
            }
            for(i in 0..1){
                val x=w*(if(i==0).06f else .94f)
                drawCircle(Brush.radialGradient(listOf(Color(0x8cffa66d),Color.Transparent),Offset(x,h*.24f),h*.26f),h*.26f,Offset(x,h*.24f))
                drawRoundRect(Color(0xffffddb0),Offset(x-w*.004f,h*.19f),Size(w*.008f,h*.11f),CornerRadius(7f))
            }
        }
        content()
    }
}

@Composable
internal fun Auditorium(members:List<JsonObject>){
    val accepted=members.filter{it.flag("accepted")}
    val rows=max(3,ceil(accepted.size/6.0).toInt())
    SetPiece(Modifier.height((rows*90+58).dp)){
        BoxWithConstraints(Modifier.fillMaxSize()){
            val w=maxWidth
            for(i in rows-1 downTo 0){
                val perRow=6
                val guests=accepted.drop(i*perRow).take(perRow)
                val width=(w*.145f)*(1f-i*.035f)
                val y=20.dp+90.dp*(rows-i-1)
                for(c in 0 until 6){
                    val offset=c-2.5f
                    val x=w/2+width*offset-width/2
                    Box(Modifier.offset(x,y+(abs(offset)*-3f).dp).width(width).height(126.dp)){
                        Canvas(Modifier.fillMaxSize()){
                            val seat=size.width*.9f
                            val left=(size.width-seat)/2f
                            val top=size.height*.17f
                            val radius=CornerRadius(seat*.24f)
                            drawRoundRect(Color(0xff350f22),Offset(left,top),Size(seat,size.height*.84f),radius)
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xffc04b55),Color(0xff852538),Color(0xff370e1b)),top,size.height),
                                Offset(left+2f,top+2f),Size(seat-4f,size.height*.79f),radius)
                            drawRoundRect(Color(0x50ffab91),Offset(left+seat*.085f,top+seat*.07f),Size(seat*.83f,size.height*.64f),radius,style=Stroke(1.6f))
                            drawRoundRect(Color(0xff481424),Offset(left,top+size.height*.58f),Size(seat,size.height*.2f),CornerRadius(12f))
                            for(dx in listOf(0f,.9f))drawRoundRect(Color(0xff2b1821),Offset(left+dx*seat,top+size.height*.51f),Size(seat*.13f,size.height*.29f),CornerRadius(12f))
                        }
                    }
                }
                guests.forEachIndexed{j,m->
                    val center=listOf(2,3,1,4,0,5)[j]-2.5f
                    Column(Modifier.offset(w/2+width*center-width/2,y).width(width),horizontalAlignment=Alignment.CenterHorizontally){
                        Face(m.str("portrait"),m.str("name"),min(49,(width.value*.66f).toInt()),m.flag("online"))
                        Box(Modifier.padding(2.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xef1c1018)).padding(horizontal=5.dp,vertical=3.dp)){
                            Short(m.str("name"),12)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BallotBox(films:List<JsonObject>,winner:JsonObject?){
    SetPiece(Modifier.height(224.dp)){
        Canvas(Modifier.matchParentSize()){
            val unit=min(size.height/220,size.width/460)
            translate(center.x,center.y){
                scale(unit,unit,Offset.Zero){
                    drawOval(Color.Black.copy(.42f),Offset(-107f,53f),Size(214f,37f))
                    val gold=Color(0xffefb67e)
                    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xff471328),Color(0xff9d364a),Color(0xff581629)),-78f,78f),Offset(-78f,-18f),Size(156f,92f),CornerRadius(10f))
                    drawRoundRect(gold,Offset(-73f,-12f),Size(146f,81f),CornerRadius(8f),style=Stroke(1.5f))
                    drawRoundRect(gold,Offset(-85f,-27f),Size(170f,15f),CornerRadius(6f))
                    drawRoundRect(night,Offset(-47f,-23f),Size(94f,6f),CornerRadius(3f))
                    clipRect(-90f,-120f,90f,-19f){
                        rotate(-14f,Offset(0f,-30f)){
                            drawRoundRect(Color(0xffffe6c6),Offset(-33f,-87f),Size(66f,80f),CornerRadius(5f))
                            drawLine(Color(0xff802539),Offset(-13f,-58f),Offset(-4f,-48f),4f,StrokeCap.Round)
                            drawLine(Color(0xff802539),Offset(-4f,-48f),Offset(15f,-69f),4f,StrokeCap.Round)
                        }
                    }
                }
            }
        }
        Box(Modifier.offset(y=27.dp)){Glyph(com.nuvio.tv.ui.components.LoungeSeat,36,pink)}
        films.take(6).reversed().forEachIndexed{reverse,film->
            val i=min(6,films.size)-1-reverse
            val offset=i/2
            Box(Modifier.align(if(i%2==0)Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(.32f),contentAlignment=Alignment.Center){
                Box(Modifier.offset(x=((if(i%2==0)-1 else 1)*offset*13).dp,y=(offset*4).dp).rotate((if(i%2==0)-1f else 1f)*(5+offset*6)).border(if(winner==film)3.dp else 1.dp,if(winner==film)pink else Color.White.copy(.24f),RoundedCornerShape(8.dp)).padding(3.dp)){
                    TitleArt(film.str("title"),film.str("imdb"),88)
                }
            }
        }
    }
}
