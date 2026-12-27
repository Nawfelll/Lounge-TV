package com.nawflix.friend

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal val LocalSmall = compositionLocalOf { false }
internal val LocalTv = compositionLocalOf { false }
internal val LocalInvite = compositionLocalOf<()->Unit> { {} }
internal val LocalHistorySettings = compositionLocalOf<()->Unit> { {} }
internal val LocalHasFriends = compositionLocalOf { false }
internal val LocalRecord = compositionLocalOf { false }
internal val hairline = Color.White.copy(.105f)
internal val surface = Color(0xFF1B1A20)
internal val pale = Color(0xFFE7E2EA)
internal val paper = Color(0xFF121116)

@Composable
internal fun Glyph(icon:ImageVector, size:Int=19, tint:Color=pale, label:String?=null) =
    Image(icon,label,Modifier.size(size.dp),colorFilter=ColorFilter.tint(tint))

@Composable
internal fun Rule() = Spacer(Modifier.fillMaxWidth().height(1.dp).background(hairline))

@Composable
internal fun Section(title:String, action:@Composable RowScope.()->Unit={}) {
    Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)){Label(title,if(LocalSmall.current)19 else 22,Color.White,true)}
        action()
    }
}

@Composable
internal fun QuietAction(title:String, icon:ImageVector?=null, active:Boolean=false, action:()->Unit){
    val interaction=remember{MutableInteractionSource()}
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val color=when{active->pink;focused||hovered->Color.White;else->muted}
    val shape=RoundedCornerShape(10.dp)
    Row(Modifier.clip(shape).background(if(hovered||focused)Color.White.copy(.085f) else Color.Transparent)
        .border(2.dp,if(focused)pink else Color.Transparent,shape)
        .clickable(interactionSource=interaction,indication=null,role=Role.Button,onClick=action)
        .padding(horizontal=9.dp,vertical=10.dp),
        horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null)Glyph(icon,18,color)
        Short(title,14,color)
    }
}

@Composable
internal fun Strip(items:List<String>, current:String, main:Boolean=false, select:(String)->Unit) {
    val small=LocalSmall.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement=Arrangement.spacedBy(if(small)4.dp else if(main)16.dp else 8.dp)) {
        items.forEach { title->
            val source=remember{MutableInteractionSource()}
            val hover by source.collectIsHoveredAsState()
            val focus by source.collectIsFocusedAsState()
            val chosen=current==title
            val shape=RoundedCornerShape(10.dp)
            val tone=if(chosen||hover||focus) Color.White else muted
            Column(Modifier.clip(shape).background(if(hover||focus)Color.White.copy(.07f) else Color.Transparent)
                .border(2.dp,if(focus)pink else Color.Transparent,shape)
                .semantics{selected=chosen}
                .clickable(interactionSource=source,indication=null,role=Role.Tab){select(title)}
                .padding(horizontal=if(small)7.dp else 12.dp).width(IntrinsicSize.Max),
                horizontalAlignment=Alignment.CenterHorizontally){
                Spacer(Modifier.height(9.dp))
                Short(title,if(main&&!small)17 else 15,tone)
                Spacer(Modifier.height(9.dp))
                val portion by animateFloatAsState(if(chosen)1f else 0f,tween(160))
                Spacer(Modifier.fillMaxWidth(portion).height(2.dp).background(pink,CircleShape))
            }
        }
    }
}

@Composable
internal fun Choice(title:String, enabled:Boolean, detail:String="", toggle:()->Unit) {
    val src=remember{MutableInteractionSource()}
    val hover by src.collectIsHoveredAsState()
    val focus by src.collectIsFocusedAsState()
    val amount by animateFloatAsState(if(enabled)1f else 0f,tween(165))
    Row(Modifier.fillMaxWidth().clip(field)
        .background(if(focus||hover)Color.White.copy(.055f) else Color.Transparent)
        .border(2.dp,if(focus)pink else Color.Transparent,field)
        .semantics{toggleableState=ToggleableState(enabled)}
        .clickable(interactionSource=src,indication=null,role=Role.Switch,onClick=toggle)
        .padding(horizontal=12.dp, vertical=13.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Label(title,16,Color.White,true)
            if(detail.isNotEmpty())Label(detail,14)
        }
        Box(Modifier.size(42.dp,24.dp).background(lerp(Color(0xFF514F59),pink,amount),CircleShape).padding(3.dp)) {
            Box(Modifier.offset(x=(18*amount).dp).size(18.dp).background(lerp(Color.White,night,amount),CircleShape))
        }
    }
}

// Read only bundled assets. Lounge never forwards someone's viewing history to a search service.
private val artCache=object: java.util.LinkedHashMap<String,ByteArray>(16,0.75f,true){
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,ByteArray>?):Boolean=size>12
}
internal val posters=mapOf("interstellar" to "space-p","dune" to "dune-p","dune deuxieme partie" to "dune-p",
    "premier contact" to "arrival","arrival" to "arrival","blade runner 2049" to "runner-p",
    "game of thrones" to "got","dark" to "dark-p","stranger things" to "stranger-p",
    "peaky blinders" to "peaky-p","breaking bad" to "breaking-p","the last of us" to "last-p")

@Composable
internal fun Still(id:String,modifier:Modifier=Modifier) {
    if(id.isBlank())return
    if(id.startsWith("hd-") && id !in hdArt){
        val imdb=id.removePrefix("hd-")
        if(posterUrl(imdb)!=null)AsyncImage(model="https://images.metahub.space/background/large/$imdb/img",
            contentDescription=null,modifier=modifier,contentScale=ContentScale.Crop)
        return
    }
    val art by key(id){produceState<ByteArray?>(null,id){
        value=null
        value=withContext(Dispatchers.IO){
            synchronized(artCache) {
                artCache[id] ?: runCatching{
                    val path=if(id=="ane")"/friend/ane.jpg" else if(id in hdArt)"/friend/hd/"+hdArt.getValue(id).id+".jpg" else "/friend/$id.webp"
                    FriendClient::class.java.getResourceAsStream(path)?.use { it.readBytes() }
                }.getOrNull()?.also { artCache[id]=it }
            }
        }
    }
    }
    art?.let { AsyncImage(model=it,contentDescription=null,modifier=modifier,alignment=if(id=="office34")BiasAlignment(0f,-.87f) else if(id=="hd-tt5687612")BiasAlignment(0f,-.84f) else if(id=="hd-tt0066207")BiasAlignment(0f,-.57f) else if(id in hdArt)BiasAlignment(0f,-.28f) else Alignment.Center,contentScale=ContentScale.Crop) }
}

// Exact title matches only. Do not query an external catalogue with the contents of the journal.
internal val LocalArtIds=compositionLocalOf<Map<String,String>>{emptyMap()}
internal fun filmKey(title:String)=title.substringBefore(" · S").trim().lowercase()
internal fun libraryArt(items:Sequence<Pair<String,String>>):Map<String,String>{
    val unique=mutableMapOf<String,String>()
    for((title,id) in items) {
        if(posterUrl(id)==null)continue
        val key=filmKey(title)
        if(key.isEmpty())continue
        unique[key]=if(key !in unique || unique[key]==id)id else ""
    }
    return unique.filterValues{it.isNotEmpty()}
}

@Composable
internal fun TitleArt(title:String,imdb:String="",size:Int=48) {
    val id=posters[title.substringBefore(" · S").searchable()]
    val matched=LocalArtIds.current[filmKey(title)] ?: featuredTitles.firstOrNull{filmKey(it.title)==filmKey(title)}?.id.orEmpty()
    Box(Modifier.size(size.dp,(size*1.48f).dp).clip(RoundedCornerShape(7.dp)).background(surface),contentAlignment=Alignment.Center){
        if(imdb.isBlank() && matched.isBlank() && id!=null)Still(id,Modifier.fillMaxSize())
        else {
            if(id!=null)Still(id,Modifier.fillMaxSize())
            else Glyph(Icons.Outlined.LocalMovies,22,muted)
            posterUrl(imdb.ifEmpty{matched})?.let{AsyncImage(model=it,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())}
        }
    }
}

@Composable
private fun Fan(ids:List<String>,modifier:Modifier) {
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center){
        val width=minOf(maxWidth*.37f,maxHeight*.55f)
        listOf(-1,1,0).forEach { pos->
            val w=if(pos==0)width else width*.92f
            Box(Modifier.offset(x=width*(pos*.76f),y=if(pos==0)0.dp else width*.12f)
                .rotate(10f*pos).size(w,w*1.49f).shadow(11.dp,field).clip(field).background(surface)
                .border(1.dp,Color.White.copy(.24f),field)){
                Still(ids[pos+1],Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun Scene(art:String, height:Int=264, modifier:Modifier=Modifier, compact:Boolean=false,
                   content:@Composable ColumnScope.()->Unit) {
    val small=LocalSmall.current
    val rack=when(art){
        "sunday"->listOf("dune-p","space-p","runner-p")
        "shows"->listOf("dark-p","stranger-p","breaking-p")
        "vote"->listOf("arrival","runner-p","space-p")
        else->null
    }
    val bg=when(art){
        "arrakis"->Color(0xFF261C18)
        "stars1"->Color(0xFF0D1A24)
        "office34"->Color(0xFF201D20)
        "miller"->Color(0xFF171D27)
        "interstellar"->Color(0xFF17191E)
        "sunday"->Color(0xFF181F2B)
        "shows"->Color(0xFF271C21)
        "vote","blade-runner"->Color(0xFF251A2C)
        else->surface
    }
    val pad=if(compact)20 else if(small||LocalTv.current)24 else 34
    val h=if(compact)height else if(LocalTv.current)minOf(height,222) else if(small)minOf(height,235) else height
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(if(compact)17.dp else 24.dp)).background(bg)
        .heightIn(min=h.dp),contentAlignment=Alignment.CenterStart) {
        Box(Modifier.matchParentSize()){
            if(rack!=null) {
                Fan(rack,Modifier.align(Alignment.CenterEnd).fillMaxHeight(.85f).fillMaxWidth(.44f).padding(end=(pad/2).dp))
            } else if(art.isNotEmpty()){
                val width=when(art){
                    "blade-runner"->.68f
                    "arrakis","office34"->.59f
                    in hdArt->if(compact).69f else .62f
                    "miller","stars1"->.67f
                    else->if(compact).81f else .7f
                }
                Still(art,Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(width)
                    .graphicsLayer { if(art=="blade-runner"||art=="miller") scaleX=-1f })
                // Scrim stays on the text side so the still keeps its original contrast.
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to bg, (1f-width+.015f) to bg, .52f to bg.copy(.86f), .76f to bg.copy(.05f),1f to Color.Transparent)))
            }
        }
        Column(Modifier.fillMaxWidth(if(rack!=null).55f else if(compact).75f else if(art=="arrakis"||art=="office34").57f else .62f)
            .padding(start=pad.dp,end=12.dp,top=(pad*.83f).dp,bottom=(pad*.83f).dp),
            verticalArrangement=Arrangement.spacedBy(if(compact)6.dp else 10.dp),content=content)
    }
}

@Composable
internal fun Feature(art:String, title:String, text:String, date:String="",height:Int=278,
                     actions:@Composable ColumnScope.()->Unit={}) {
    Scene(art,height) {
        if(date.isNotBlank())Label(date,15,pink,true)
        Label(title,if(LocalSmall.current || LocalTv.current)27 else 33,Color.White,true)
        Label(text,16,pale)
        actions()
    }
}

@Composable
internal fun OpenInvite(){
    Spacer(Modifier.height(2.dp))
    Button("Ajouter un ami",accent=true,icon=Icons.Outlined.PersonAdd,click=LocalInvite.current)
}

@Composable
internal fun PendingScene(){
    Box(Modifier.fillMaxWidth().height(216.dp).clip(RoundedCornerShape(22.dp)).background(surface),
        contentAlignment=Alignment.CenterStart){
        Column(Modifier.fillMaxWidth(.54f).padding(26.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            listOf(.6f,1f,.77f).forEachIndexed{i,p->
                Spacer(Modifier.fillMaxWidth(p).height(if(i==0)24.dp else 13.dp).background(hairline,field))
            }
        }
    }
}
