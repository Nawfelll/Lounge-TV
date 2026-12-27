package com.nawflix.friend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

private val seats=linkedMapOf("velvet" to "Velours", "linen" to "Lin", "jade" to "Jade")
private val lights=linkedMapOf("amber" to "Ambre", "blue" to "Bleu nuit", "rose" to "Rose")
private val trims=linkedMapOf("classic" to "Sobre", "stars" to "Étoiles", "deco" to "Art déco")

internal data class RoomDesign(
    val seat:String="velvet", val light:String="amber", val decor:String="classic",
    val leftArt:String="", val rightArt:String=""
){
    companion object {
        fun from(room:JsonObject)=RoomDesign(
            room.str("seat").takeIf{it in seats}?:"velvet",
            room.str("light").takeIf{it in lights}?:"amber",
            room.str("decor").takeIf{it in trims}?:"classic",
            room.str("leftArt"),room.str("rightArt")
        )
    }

    fun cycle(key:String):RoomDesign{
        fun next(values:Map<String,String>,current:String)=values.keys.toList()[(values.keys.indexOf(current)+1)%values.size]
        return when(key){
            "seat"->copy(seat=next(seats,seat))
            "light"->copy(light=next(lights,light))
            else->copy(decor=next(trims,decor))
        }
    }
    val background get()=if(seat=="velvet" && light=="amber")"lounge-room" else "lounge-$seat-$light"

    fun writeTo(target:JsonObjectBuilder){
        target.put("seat",seat)
        target.put("light",light)
        target.put("decor",decor)
        target.put("leftArt",leftArt)
        target.put("rightArt",rightArt)
    }

    // Only the editor hides proposals so both permanent posters stay accessible.
    fun applyTo(room:JsonObject,preview:Boolean=false)=buildJsonObject {
        room.forEach { (name,value)->put(name,value) }
        writeTo(this)
        if(preview)put("items",JsonArray(emptyList()))
    }
}

@Composable
internal fun RoomSettings(d:RoomDesign,busy:Boolean,update:(RoomDesign)->Unit,cancel:()->Unit,save:()->Unit){
    @Composable fun Choice(label:String,values:Map<String,String>,current:String,select:(String)->Unit){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.width(90.dp)){Short(label,15,pale)}
            Strip(values.values.toList(),values.getValue(current)){name->
                if(!busy)select(values.entries.first{it.value==name}.key)
            }
        }
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Choice("Canapés",seats,d.seat){update(d.copy(seat=it))}
        Choice("Lumière",lights,d.light){update(d.copy(light=it))}
        Choice("Décor",trims,d.decor){update(d.copy(decor=it))}
        Label("Clique sur les cadres pour choisir tes affiches. Les films proposés passent devant pendant le vote.",14,muted)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            if(busy)Short("Enregistrement…",14,pale) else {
                Button("Enregistrer le salon",accent=true,click=save)
                TextAction("Annuler",action=cancel)
            }
        }
    }
}

@Composable
internal fun RoomTrim(style:String,modifier:Modifier){
    if(style=="classic")return
    Canvas(modifier){
        val unit=size.width/1800f
        val gold=Color(0xFFFFDBA7)
        fun p(x:Int,y:Int)=Offset(x*unit,y*unit)
        for(sign in listOf(-1,1)){
            fun at(x:Int,y:Int)=p(900+sign*x,y)
            if(style=="deco"){
                for(i in 0..2){
                    val offset=i*10
                    val tint=gold.copy(alpha=if(i==1).85f else .43f)
                    drawLine(tint,at(52+offset,56+offset),at(300,56+offset),unit*2)
                    drawLine(tint,at(300,56+offset),at(348-offset,104),unit*2)
                    drawLine(tint,at(348-offset,104),at(348-offset,113),unit*2)
                    drawLine(tint,p(900,29+offset),at(30-offset,59),unit*2)
                    drawLine(tint,p(900,89-offset),at(30-offset,59),unit*2)
                }
            }else{
                listOf(53,85,40,65,91,37,77).forEachIndexed{i,y->
                    val center=at(i*53+29,if(sign<0)y else 126-y)
                    val radius=if(i%3==0)10 else 6
                    drawLine(gold.copy(.39f),Offset(center.x,0f),center,unit)
                    drawCircle(gold.copy(.15f),radius*1.6f*unit,center)
                    drawCircle(gold,3.8f*unit,center)
                    for(v in listOf(p(radius,0),p(0,radius)))drawLine(gold,center-v,center+v,2*unit)
                }
            }
        }
    }
}
