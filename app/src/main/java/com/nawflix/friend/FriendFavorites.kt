package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal data class Pick(val title:String,val id:String="",val kind:String="",val year:String="",val original:String="",val animation:Boolean=false) {
    val category:String get()=if(animation)"cartoon" else kind
    val label:String get()=when(category){"movie"->"Film";"series"->"Série";"cartoon"->"Dessin animé";else->""}
    fun matches(q:String)=title.searchable().contains(q)||original.searchable().contains(q)
}

internal fun JsonObject.picks():List<Pick>{
    val art=get("art") as? JsonArray
    return films().mapIndexed{i,name->
        val id=(art?.getOrNull(i) as? JsonPrimitive)?.contentOrNull?.takeIf{posterUrl(it)!=null}.orEmpty()
        if(id.isBlank())Pick(name) else featuredTitles.find{it.id==id}?.copy(title=name)?:Pick(name,id)
    }
}

internal fun searchLocal(query:String,library:Map<String,String>):List<Pick>{
    val key=query.searchable()
    if(key.length<2)return emptyList()
    val bundled=featuredTitles.filter{it.matches(key)}
    val own=library.entries.asSequence().filter{it.key.searchable().contains(key)}
        .map{Pick(it.key.replaceFirstChar{c->c.uppercase()}.take(64),it.value)}.toList()
    return (bundled+own).distinctBy{it.id}.sortedBy{when{
        it.title.searchable()==key -> 0
        it.title.searchable().startsWith(key)->1
        else->2
    }}.take(5)
}

internal suspend fun searchOnline(query:String):List<Pick> = coroutineScope {
    val calls=listOf("movie","series").map{kind->
        async {
            try{
                findFilms(query,kind).map{row->
                    val id=row.str("id")
                    val categories=(row["genres"] as? JsonArray).orEmpty().mapNotNull{(it as? JsonPrimitive)?.contentOrNull}
                    val match=featuredTitles.find{it.id==id}?:Pick(row.str("name").take(64).dropLastWhile{it.isHighSurrogate()},
                        id,kind,row.str("releaseInfo").take(4))
                    if(categories.any{it.equals("Animation",true)})match.copy(animation=true) else match
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){emptyList()}
        }
    }
    val (films,shows)=calls.awaitAll()
    (0..4).flatMap{listOfNotNull(films.getOrNull(it),shows.getOrNull(it))}
}

@Composable
private fun FilmMark(pick:Pick){
    val key=pick.id.ifBlank{LocalArtIds.current[filmKey(pick.title)].orEmpty()}
    var logo by remember(key){mutableStateOf(false)}
    Box(Modifier.fillMaxWidth().height(if(LocalSmall.current)42.dp else 51.dp),contentAlignment=Alignment.CenterStart){
        if(!logo)BasicText(pick.title,maxLines=2,overflow=TextOverflow.Ellipsis,
            style=TextStyle(color=Color.White,fontWeight=FontWeight.Bold,fontSize=15.sp,lineHeight=17.sp))
        if(posterUrl(key)!=null)AsyncImage(
            model="https://images.metahub.space/logo/medium/$key/img",contentDescription=pick.title,
            modifier=Modifier.fillMaxSize().logoOutline(),alignment=Alignment.CenterStart,contentScale=ContentScale.Fit,
            onSuccess={logo=true},onError={logo=false})
    }
}

// Tint only the silhouette behind the logo, leaving its original colours intact.
private fun Modifier.logoOutline()=drawWithCache {
    val edge=.8.dp.toPx()
    val bounds=Rect(-edge,-edge,size.width+edge,size.height+edge)
    val paint=Paint().apply{colorFilter=ColorFilter.tint(Color.White.copy(alpha=.42f))}
    onDrawWithContent {
        drawContext.canvas.saveLayer(bounds,paint)
        translate(left=-edge){this@onDrawWithContent.drawContent()}
        translate(left=edge){this@onDrawWithContent.drawContent()}
        translate(top=-edge){this@onDrawWithContent.drawContent()}
        translate(top=edge){this@onDrawWithContent.drawContent()}
        drawContext.canvas.restore()
        drawContent()
    }
}

@Composable
internal fun CreditRow(picks:List<Pick>){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(17.dp),verticalAlignment=Alignment.CenterVertically){
        picks.take(3).forEachIndexed{i,p->
            if(i>0)Spacer(Modifier.height(24.dp).width(1.dp).background(Color.White.copy(.24f)))
            Box(Modifier.weight(1f,fill=false).widthIn(max=155.dp)){key(p.id,p.title){FilmMark(p)}}
        }
    }
}

@Composable
internal fun FavoriteEntry(index:Int,pick:Pick,open:Boolean,start:(String)->Unit,
                          select:(Pick)->Unit,cover:String,applyCover:(String)->Unit,imageRequired:Boolean=false){
    val key=pick.title.trim()
    val library=LocalArtIds.current
    if(pick.id.isNotBlank() && !open){
        Row(Modifier.fillMaxWidth().background(surface,field).padding(horizontal=11.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            TitleArt(pick.title,pick.id,36)
            Column(Modifier.weight(1f)){
                Short(pick.title,16)
                if(pick.label.isNotBlank())Short(listOf(pick.label,pick.year).filter{it.isNotBlank()}.joinToString("  "),13,muted,false)
            }
            if(index>=0 && cover!="hd-"+pick.id)IconAction("Utiliser comme bannière",Icons.Outlined.Panorama){applyCover("hd-"+pick.id)}
            IconAction("Modifier "+pick.title,Icons.Outlined.Edit){start(pick.title)}
            IconAction("Retirer "+pick.title,Icons.Outlined.Close){select(Pick(""))}
        }
        return
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        Box(Modifier.weight(1f)){Entry(pick.title,if(index<0)"Rechercher un film ou une série" else "Film ou série "+(index+1),if(index<0)96 else 64){start(it)}}
        if(pick.title.isNotBlank())IconAction("Vider le champ",Icons.Outlined.Close){select(Pick(""))}
    }
    if(!open || key.length<2)return
    val local=remember(key,library){searchLocal(key,library)}
    var more by remember(key){mutableStateOf<List<Pick>?>(null)}
    LaunchedEffect(key){
        delay(400)
        more=searchOnline(key)
    }
    val suggestions=remember(local,more,key){
        val online=more.orEmpty().associateBy{it.id}
        (local.map{if(it.kind.isBlank())online[it.id]?:it else it}+more.orEmpty()).distinctBy{it.id}.sortedBy{
            when{it.title.equals(key,true)->0;it.title.startsWith(key,true)->1;it.matches(key.searchable())->2;else->3}
        }
    }
    var limit by remember(key){mutableIntStateOf(5)}
    Column(Modifier.fillMaxWidth().background(surface,field).padding(6.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        if(suggestions.isEmpty())Box(Modifier.padding(10.dp)){
            Label(if(more==null)"Recherche en cours…" else if(imageRequired)"Aucune affiche trouvée. Essaie un autre titre." else "Aucun résultat. Tu peux conserver le titre saisi.",14)
        }
        suggestions.take(limit).forEach{item->
            key(item.id){
                val source=remember{MutableInteractionSource()}
                val focus by source.collectIsFocusedAsState()
                val hover by source.collectIsHoveredAsState()
                Row(Modifier.fillMaxWidth().clip(field)
                    .background(if(focus||hover)Color.White.copy(.095f) else Color.Transparent)
                    .border(2.dp,if(focus)pink else Color.Transparent,field)
                    .clickable(interactionSource=source,indication=null,role=Role.Button){select(item)}
                    .padding(horizontal=10.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    TitleArt(item.title,item.id,32)
                    Box(Modifier.weight(1f)){Short(item.title,15)}
                    Short(item.label,13,muted,false)
                    Short(item.year,13,muted,false)
                    Glyph(Icons.Outlined.Add,18,pink)
                }
            }
        }
        if(suggestions.size>limit)QuietAction("Afficher plus de résultats",Icons.Outlined.ExpandMore){limit+=6}
        if(!imageRequired)QuietAction("Garder le texte seul",Icons.Outlined.Check){select(Pick(key))}
    }
}

@Composable
internal fun IconAction(title:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit){
    val src=remember{MutableInteractionSource()}
    val hovered by src.collectIsHoveredAsState()
    val focused by src.collectIsFocusedAsState()
    Box(Modifier.size(39.dp).clip(CircleShape).background(if(hovered||focused)hairline else Color.Transparent)
        .border(2.dp,if(focused)pink else Color.Transparent,CircleShape)
        .clickable(interactionSource=src,indication=null,role=Role.Button,onClick=click),
        contentAlignment=Alignment.Center){
        Glyph(icon,19,if(hovered||focused)pink else muted,title)
    }
}

@Composable
internal fun ProfileDesign(info:JsonObject,client:FriendClient?,portraitOpen:Boolean,open:((Boolean)->Unit)?,portrait:(String)->Unit,preview:@Composable (JsonObject)->Unit,save:(String,List<Pick>,String)->Unit){
    var frame by remember(info.str("ornament")){mutableStateOf(info.str("ornament"))}
    var collection by remember{mutableStateOf<JsonObject?>(null)}
    var retry by remember{mutableStateOf(0)}
    var failed by remember{mutableStateOf(false)}
    LaunchedEffect(retry,info.str("me")){
        failed=false
        if(client!=null)try{collection=client.call("f-ornaments")}
        catch(e:CancellationException){throw e}
        catch(_:Exception){failed=true}
    }
    val stored=info.picks()
    var style by remember(info.str("banner")){mutableStateOf(info.str("banner"))}
    var choices by remember(stored){mutableStateOf(List(3){stored.getOrNull(it)?:Pick("")})}
    var edit by remember{mutableStateOf(-1)}
    val titles=choices.map{it.copy(title=it.title.trim())}.filter{it.title.isNotBlank()}.distinctBy{it.title}
    val changed=style!=info.str("banner")||titles!=stored||frame!=info.str("ornament")
    val custom=JsonObject(info+mapOf(
        "banner" to JsonPrimitive(style),"ornament" to JsonPrimitive(frame),
        "favorites" to JsonArray(titles.map{JsonPrimitive(it.title)}),"art" to JsonArray(titles.map{JsonPrimitive(it.id)})
    ))
    var pane by remember{mutableStateOf("Coups de cœur")}
    var query by remember{mutableStateOf("")}
    val section=if(portraitOpen)"Portrait" else pane
    preview(custom)
    Rule()
    val nav:@Composable ()->Unit={
        Strip(listOf("Coups de cœur","Bannière","Portrait","Ornements"),section){next->
            edit=-1
            pane=next
            open?.invoke(next=="Portrait")
        }
    }
    val apply:@Composable ()->Unit={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            IconAction("Annuler les changements",Icons.Outlined.Undo){
                style=info.str("banner");frame=info.str("ornament")
                choices=List(3){stored.getOrNull(it)?:Pick("")};edit=-1
            }
            Button("Enregistrer",accent=true,icon=Icons.Outlined.Check){
                edit=-1
                save(style,titles,frame)
            }
        }
    }
    if(LocalSmall.current){
        nav()
        if(changed)apply()
    }else{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){nav()}
            if(changed)apply()
        }
    }
    when(section){
        "Portrait"->FriendPicker(info.str("portrait"),info.str("me"),true,{visible->
            if(!visible)pane="Coups de cœur"
            open?.invoke(visible)
        }){value->
            if(value!=info.str("portrait"))portrait(value)
            pane="Coups de cœur";open?.invoke(false)
        }
        "Bannière"->CoverPicker(style,true){style=it;pane="Coups de cœur"}
        "Ornements"->{
            collection?.let{OrnamentShelf(it,frame,info.str("ornament"),true){frame=it}}
            if(failed)QuietAction("Recharger les ornements",Icons.Outlined.Refresh){retry++}
            else if(collection==null)Label("Chargement des ornements…",15,pale)
        }
        else->{
            if(edit>=0){
                val slot=edit
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){Label("Film ou série "+(slot+1),17,Color.White,true)}
                    QuietAction("Fermer la recherche",Icons.Outlined.Close){edit=-1}
                }
                FavoriteEntry(slot,Pick(query),true,{query=it},{chosen->
                    choices=choices.toMutableList().apply{
                        val other=indexOfFirst{item->chosen.title.isNotBlank() && (if(chosen.id.isNotBlank())item.id==chosen.id else item.title==chosen.title)}
                        if(other>=0 && other!=slot)set(other,get(slot))
                        set(slot,chosen)
                    }
                    edit=-1
                },style,{style=it})
            }else{
                val columns=if(LocalSmall.current)1 else 3
                choices.indices.chunked(columns).forEach{indices->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        indices.forEach{i->
                            val film=choices[i]
                            val empty=film.title.isBlank()
                            val source=remember{MutableInteractionSource()}
                            val hovered by source.collectIsHoveredAsState()
                            val focused by source.collectIsFocusedAsState()
                            val shape=androidx.compose.foundation.shape.RoundedCornerShape(15.dp)
                            val description=if(empty)"Ajouter le titre "+(i+1) else "Modifier "+film.title
                            Box(Modifier.weight(1f).height(if(LocalSmall.current)100.dp else 143.dp)
                                .clip(shape).background(surface)
                                .border(1.dp,if(focused||hovered)pink else hairline,shape)
                                .semantics{contentDescription=description}
                                .clickable(interactionSource=source,indication=null,role=Role.Button){query="";edit=i}){
                                if(empty){
                                    Row(Modifier.align(Alignment.Center),verticalAlignment=Alignment.CenterVertically,
                                        horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        Glyph(Icons.Outlined.Add,20,pink)
                                        Short("Ajouter un titre",15,pale,false)
                                    }
                                }else{
                                    if(posterUrl(film.id)!=null)Still("hd-"+film.id,Modifier.matchParentSize())
                                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xE3110D14),Color(0x33110D14)))))
                                    Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(.7f).padding(start=19.dp)){FilmMark(film)}
                                    Column(Modifier.align(Alignment.CenterEnd).padding(end=7.dp)
                                        .background(Color(0x980D0C10),CircleShape)){
                                        if(film.id.isNotBlank() && style!="hd-"+film.id)
                                            IconAction("Bannière de "+film.title,Icons.Outlined.Panorama){style="hd-"+film.id}
                                        IconAction("Retirer "+film.title,Icons.Outlined.Close){choices=choices.toMutableList().apply{set(i,Pick(""))}}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoverPicker(selected:String,inline:Boolean=false,change:(String)->Unit){
    var open by remember{mutableStateOf(inline)}
    var filter by remember{mutableStateOf("Tout")}
    var query by remember{mutableStateOf("")}
    var page by remember(filter,query){mutableStateOf(0)}
    val options=remember(filter,query){
        val hd=featuredTitles.filter{
            (filter=="Tout"||filter=="Films"&&it.kind=="movie"||filter=="Séries"&&it.kind=="series")&&it.matches(query.searchable())
        }.map{"hd-"+it.id to it.title}
        hd+if(filter=="Tout"||filter=="Originales")banners.filterValues{query.searchable() in it.searchable()}.toList() else emptyList()
    }
    val caption=hdArt[selected]?.title ?: banners[selected] ?: "Image du titre"
    if(!inline)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Button(if(open)"Fermer la galerie" else "Choisir une bannière",icon=if(open)Icons.Outlined.ExpandLess else Icons.Outlined.Panorama){open=!open}
        Box(Modifier.weight(1f)){Short(caption,14,muted,false)}
    }
    if(!open)return
    Entry(query,"Rechercher un film ou une série",60){query=it}
    Strip(listOf("Tout","Films","Séries","Originales"),filter){filter=it}
    if(options.isEmpty())Label("Aucune bannière pour cette recherche.")
    val count=6
    val pages=(options.size+count-1)/count
    options.drop(page*count).take(count).chunked(3).forEach{line->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            line.forEach{(id,title)->
                key(id){
                    val interaction=remember{MutableInteractionSource()}
                    val focus by interaction.collectIsFocusedAsState()
                    val hover by interaction.collectIsHoveredAsState()
                    Column(Modifier.weight(1f).clip(field).semantics{contentDescription=title;this.selected=id==selected}
                        .clickable(interactionSource=interaction,indication=null,role=Role.Button){change(id);open=false},
                        verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Box(Modifier.fillMaxWidth().aspectRatio(16f/9).clip(field).background(surface)
                            .border(2.dp,if(focus||id==selected)pink else if(hover)pale else Color.Transparent,field),
                            contentAlignment=Alignment.Center){
                            if(id.isBlank())Glyph(Icons.Outlined.Block) else Still(id,Modifier.matchParentSize().padding(3.dp).clip(field))
                            if(id==selected)Box(Modifier.background(pink,CircleShape).padding(4.dp)){Glyph(Icons.Outlined.Check,18,night)}
                        }
                        Short(title,13,if(focus||id==selected||hover)pink else pale)
                    }
                }
            }
            repeat(3-line.size){Spacer(Modifier.weight(1f))}
        }
    }
    if(pages>1)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        if(page>0)QuietAction("Précédent",Icons.Outlined.ChevronLeft){page--}
        Spacer(Modifier.weight(1f))
        Short((page+1).toString()+" sur "+pages,14,muted)
        if(page+1<pages)QuietAction("Suivant",Icons.Outlined.ChevronRight){page++}
    }
}
