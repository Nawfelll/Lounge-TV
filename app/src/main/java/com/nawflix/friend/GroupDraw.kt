package com.nawflix.friend

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale


import com.nuvio.tv.ui.components.*

internal fun JsonObject.asPick():Pick {
    val imdb=str("imdb")
    val title=str("title")
    val known=featuredTitles.singleOrNull{if(imdb.isBlank())it.title.equals(title,true) else it.id==imdb}
    return Pick(title,imdb,str("kind").ifBlank{known?.category.orEmpty()})
}

internal fun Pick.drawMessage()=when(category){
    "movie" -> "Le film « "+title+" » a été choisi."
    "series" -> "La série « "+title+" » a été choisie."
    "cartoon" -> "Le dessin animé « "+title+" » a été choisi."
    else -> "Le titre « "+title+" » a été choisi."
}

@Composable
internal fun CategoryChoice(pick:Pick,select:(Pick)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
        for(kind in listOf("movie","series","cartoon")){
            val next=pick.copy(kind=kind)
            QuietAction(next.label,active=kind==pick.kind){select(next)}
        }
    }
}

@Composable
internal fun MokaMoment(pose:MokaPose,size:Int){
    key(pose){
        val t by mokaClock(1450)
        MokaFigure(t,pose,Modifier.size(size.dp))
    }
}

@Composable
internal fun GroupDraw(data:JsonObject,busy:Boolean,error:String,add:()->Unit,schedule:(Pick)->Unit,draw:(List<String>)->Unit){
    val items=data.rows("items").sortedByDescending{it.str("added").toLongOrNull()?:0}
    val ids=items.map{it.str("id")}.sorted()
    val current=data["draw"] as? JsonObject
    val pool=(current?.get("pool") as? JsonArray)?.map{it.jsonPrimitive.content}?.sorted().orEmpty()
    val result=items.find{it.str("id")==current?.str("winner")}
    var editing by remember(ids,current){mutableStateOf(false)}
    var selection by remember(ids,current){mutableStateOf(ids.toSet())}
    var animate by remember{mutableStateOf(false)}
    LaunchedEffect(animate){if(animate){delay(12000);animate=false}}
    val active=items.filter{it.str("id") in selection}
    val winner=result?.asPick()
    LaunchedEffect(error){if(error.isNotBlank())animate=false}
    if(items.size<2){
        Row(verticalAlignment=Alignment.CenterVertically){
            MokaMoment(MokaPose.WELCOME,112)
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                Label("Il faut au moins deux titres pour le tirage.",18,Color.White,true)
                Button("Voir les propositions",icon=Icons.Outlined.Movie,click=add)
            }
        }
        return
    }
    if(animate && winner!=null && selection.sorted()==pool){
        MokaDraw(items.filter{it.str("id") in pool}.map{it.asPick()},winner){animate=false}
        return
    }
    if(winner!=null && !editing){
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
            TitleArt(winner.title,winner.id,if(LocalSmall.current)82 else 116)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Label(winner.drawMessage(),if(LocalSmall.current)20 else 24,Color.White,true)
                Button("Programmer une séance",accent=true){schedule(winner)}
                TextAction("Changer la sélection"){editing=true}
            }
            if(!LocalSmall.current)MokaMoment(MokaPose.OK,106)
        }
        return
    }
    BallotBox(active,null)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){Short(when(selection.size){0,1->"Sélectionne au moins deux titres";else->selection.size.toString()+" titres en jeu"},16,pale)}
        if(selection.sorted()==pool && result!=null)TextAction("Voir le résultat"){editing=false}
        else if(selection.size>=2)Button(if(busy)"Tirage…" else "Tirer au sort",accent=true,icon=Icons.Outlined.Shuffle){
            if(!busy && !animate){animate=true;draw(selection.toList())}
        }
    }
    if(items.size>2)TextAction(if(selection.size==ids.size)"Tout désélectionner" else "Tout sélectionner"){
        if(!busy)selection=if(selection.size==ids.size)emptySet() else ids.toSet()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val columns=if(maxWidth>=740.dp)3 else if(maxWidth>=455.dp)2 else 1
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            items.chunked(columns).forEach{line->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    line.forEach{item->
                        val id=item.str("id")
                        val picked=id in selection
                        Tile(Modifier.weight(1f),picked,{if(!busy)selection=if(picked)selection-id else selection+id}){
                            TitleArt(item.str("title"),item.str("imdb"),36)
                            Column(Modifier.weight(1f)){
                                Short(item.str("title"),15)
                                Short(item.str("author"),13,muted,false)
                            }
                            Glyph(if(picked)Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,18,if(picked)pink else muted)
                        }
                    }
                    repeat(columns-line.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}
