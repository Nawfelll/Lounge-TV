package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

private data class Frame(val name:String,val condition:String,val color:Color)
private val frames=linkedMapOf(
    "" to Frame("Aucun","Sans cadre",Color(0xFF97959D)),
    "neighbors" to Frame("Voisins","Ajoute ton premier ami",Color(0xFFF4ADC7)),
    "ticket" to Frame("Première séance","Note un film",Color(0xFFF5CE9B)),
    "bronze" to Frame("Bronze","10 films différents",Color(0xFFD58D66)),
    "silver" to Frame("Argent","100 films différents",Color(0xFFBED1E6)),
    "gold" to Frame("Or","250 films différents",Color(0xFFF9CB69)),
    "pilot" to Frame("Pilote","5 premiers épisodes de séries différentes",Color(0xFF8FDECC)),
    "marathon" to Frame("Marathon","6 épisodes d’une saison en 24 h",Color(0xFFBB9AF9)),
    "gumball" to Frame("Gumball","Termine un épisode de Gumball",Color(0xFF68CFF4))
)

internal fun frameTint(id:String):Color?=frames[id]?.color?.takeIf{id.isNotEmpty()}

internal fun Modifier.frame(id:String):Modifier{
    val tint=frames[id]?.color?:return this
    if(id.isBlank())return this
    return drawWithCache{
        val w=size.width
        val h=size.height
        val scale=if(h<60.dp.toPx()) .55f else 1f
        val r=CornerRadius(17.dp.toPx()*scale)
        val u=scale*1.dp.toPx()
        val edge=Brush.linearGradient(listOf(tint,lerp(tint,Color.White,.62f),tint.copy(.4f),tint,tint.copy(.5f)))
        val line=Stroke(1.7f*u)
        onDrawWithContent{
            drawContent()
            drawRoundRect(edge,Offset(u,u),Size(w-2*u,h-2*u),r,style=line)
            val cx=w-37*u
            val y=9*u
            when(id){
                "neighbors"->for(dx in listOf(-4,4))drawCircle(tint,6*u,Offset(cx+dx*u,y+2*u),style=line)
                "ticket"->repeat(6){drawCircle(tint,1.65f*u,Offset(w-9*u,h/2+(it-2.5f)*6*u))}
                "pilot"->listOf(tint,Color.Yellow,pink,Color.Cyan,Color.White).forEachIndexed{i,c->
                    drawRoundRect(c,Offset(cx+(i-2)*5*u,0f),Size(4*u,(8+i%2*4)*u),CornerRadius(u))}
                "marathon"->repeat(6){val x=cx+(it-3)*6*u; drawLine(tint,Offset(x,u),Offset(x-5*u,11*u),3*u)}
                "gumball"->{
                    drawCircle(tint,7*u,Offset(cx-9*u,y))
                    drawCircle(tint,7*u,Offset(cx+9*u,y))
                    drawOval(tint,Offset(cx-15*u,y-4*u),Size(30*u,20*u))
                    for(dir in listOf(-1,1))drawCircle(night,1.65f*u,Offset(cx+dir*5*u,y+5*u))
                    drawCircle(Color(0xFFFFAA67),4*u,Offset(cx-23*u,y+10*u))
                }
                else->{
                    val tier=listOf("bronze","silver","gold").indexOf(id)+1
                    repeat(tier){ i->
                        val x=cx+(i-(tier-1)/2f)*13*u
                        val gem=Path().apply{moveTo(x,y-6*u);lineTo(x+4*u,y);lineTo(x,y+6*u);lineTo(x-4*u,y);close()}
                        drawPath(gem,tint)
                    }
                    for(i in 0..3) drawRoundRect(tint,Offset(17*u+10*i*u,h-9*u),Size(6*u,4*u),CornerRadius(u))
                }
            }
        }
    }
}

@Composable
internal fun OrnamentShelf(data:JsonObject,chosen:String,current:String,inline:Boolean=false,choose:(String)->Unit){
    val unlocked=(data["unlocked"] as? JsonArray).orEmpty().map{it.jsonPrimitive.content}.toSet()+current+""
    var expanded by remember{mutableStateOf(inline)}
    if(!inline)Tile(Modifier.fillMaxWidth(),false,{expanded=!expanded}){
        Glyph(Icons.Outlined.CropFree,21,frames[chosen]?.color?:pink)
        Box(Modifier.weight(1f)){Short("Ornements",16)}
        Short(frames[chosen]?.name?:"Aucun",14,pale)
        Glyph(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore)
    }
    if(!expanded)return
    val columns=if(LocalSmall.current)1 else 2
    frames.keys.sortedByDescending{it in unlocked}.chunked(columns).forEach{row->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            for(id in row){
                val frame=frames.getValue(id)
                val available=id in unlocked
                val detail=when(id){
                    "bronze","silver","gold"->data.str("films")+" / "+frame.condition
                    "pilot"->data.str("pilots")+" / "+frame.condition
                    else->frame.condition
                }
                val item:@Composable RowScope.()->Unit={
                    Box(Modifier.size(57.dp,40.dp).background(Color(0xFF28232D),RoundedCornerShape(9.dp)).frame(id))
                    Column(Modifier.weight(1f)){
                        Short(frame.name,15,if(available)Color.White else pale)
                        if(!available)Label(detail,13)
                    }
                    if(!available)Glyph(Icons.Outlined.Lock,16,muted,"Verrouillé")
                    else if(id==chosen)Glyph(Icons.Outlined.Check,18,pink,"Sélectionné")
                }
                if(available)Tile(Modifier.weight(1f),id==chosen,{choose(id)},item)
                else Row(Modifier.weight(1f).padding(10.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(10.dp),content=item)
            }
            if(row.size<columns)Spacer(Modifier.weight(1f))
        }
    }
    Label("Seul le cadre choisi est visible par tes amis. Les séances comptent depuis ton historique Lounge.",13)
}
