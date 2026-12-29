package com.nawflix.friend

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.core.*
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

@Composable
internal fun LoungeBubble(content:@Composable ColumnScope.()->Unit){
    val shape=RoundedCornerShape(21.dp)
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xFF211F26),Color(0xFF16151A))))
        .border(1.dp,Color.White.copy(.066f),shape).padding(17.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}

@Composable
internal fun FriendTools(friend:JsonObject,panel:String,open:(String)->Unit,send:(Pick)->Unit,history:@Composable ()->Unit){
    var selected by remember(friend.str("id")){mutableStateOf(Pick(""))}
    var editing by remember(friend.str("id")){mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Button("Conseiller un titre",accent=panel=="send",icon=Icons.Outlined.Movie){
            open(if(panel=="send")"" else "send")
        }
        if(friend.flag("history"))QuietAction("Historique partagé",Icons.Outlined.History,panel=="history"){
            open(if(panel=="history")"" else "history")
        }
    }
    when(panel){
        "send"->{
            FavoriteEntry(-1,selected,editing,{selected=Pick(it);editing=true},{selected=it;editing=false},"",{})
            if(selected.title.isNotBlank())Button("Envoyer le conseil",accent=true,icon=Icons.Outlined.Send){
                send(selected.copy(title=selected.title.trim()))
            }
        }
        "history"->if(friend.flag("history"))history()
    }
}

@Composable
internal fun GroupRoom(data:JsonObject,tabs:Map<String,String>,mode:String,vote:(JsonObject)->Unit={},decorate:(Int)->Unit={},
                       content:(@Composable ColumnScope.()->Unit)?=null,change:(String)->Unit) {
    val small=LocalSmall.current
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(if(small)9.dp else 18.dp),
        verticalAlignment=Alignment.Top){
        Column(Modifier.width(if(small)172.dp else 212.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Short(data.str("name"),if(small)17 else 20)
            tabs.forEach{(key,title)->
                val icon=when(key){
                    "studio"->Icons.Outlined.Edit
                    "top"->Icons.Outlined.EmojiEvents
                    "draw"->Icons.Outlined.Shuffle
                    "members"->Icons.Outlined.Group
                    "calendar"->Icons.Outlined.CalendarToday
                    else->Icons.Outlined.Movie
                }
                Tile(Modifier.fillMaxWidth(),key==mode,{change(key)}){
                    Glyph(icon,18,if(key==mode)pink else muted)
                    Short(title,14,if(key==mode)pink else pale)
                }
            }
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)){
            if(content==null)RoomScreen(data,vote,decorate) else content()
        }
    }
}

@Composable
internal fun ColumnScope.RoomScreen(data:JsonObject,vote:(JsonObject)->Unit,decorate:(Int)->Unit,
    studio:((String)->Unit)?=null){
    val people=remember(data){data.rows("members").filter{it.flag("accepted")}}
    val playing=remember(people){people.filter{it.str("title").isNotBlank()}.groupBy{it.str("title")}}
    val titles=remember(people){playing.keys.toList()}
    var index by remember(titles){mutableStateOf(0)}
    val title=titles.getOrNull(index).orEmpty()
    val viewers=remember(playing,title,people){playing[title]?:people.sortedByDescending{it.flag("online")}}
    val proposals=remember(data){data.rows("items").sortedByDescending{it.str("added").toLongOrNull()?:0}}
    val proposalIds=remember(proposals){proposals.map{it.str("id")}}
    var wall by remember(proposalIds){mutableStateOf(0)}
    val films=proposals.drop(wall).take(2)
    val feature=films.firstOrNull()
    val screen=title.ifBlank{feature?.str("title").orEmpty()}
    val library=LocalArtIds.current
    val movie=remember(screen){featuredTitles.find{filmKey(it.title)==filmKey(screen)||filmKey(it.original)==filmKey(screen)}}
    val art=if(title.isBlank())feature?.str("imdb").orEmpty() else ""
    val filmId=art.ifBlank{movie?.id?:library[filmKey(screen)].orEmpty()}
    val display=if(filmId.isNotBlank())"hd-"+filmId else data.str("banner")
    var start by remember(viewers){mutableStateOf(0)}
    val visible=viewers.drop(start).take(5)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1800f/976f).clip(RoundedCornerShape(20.dp)).background(night)){
        val w=maxWidth
        val h=maxHeight
        val small=w<540.dp
        val design=RoomDesign.from(data)
        Still(design.background,Modifier.matchParentSize())
        RoomTrim(design.decor,Modifier.matchParentSize())
        Box(Modifier.offset(w*.322f,h*.131f).width(w*.356f).height(h*.324f).clip(ScreenShape).background(night)){
            Still(display,Modifier.matchParentSize())
            if(title.isNotBlank() || filmId.isEmpty() && screen.isNotEmpty()){
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.76f)))))
                ShortOnScreen(screen,small)
            }
        }
        if(screen.isNotEmpty())Box(Modifier.offset(w*.235f,h*.006f).width(w*.53f).height(h*.115f),contentAlignment=Alignment.Center){
            MarqueeTitle(screen,filmId,small)
        }
        if(studio!=null){
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom=12.dp).clip(CircleShape).background(night.copy(.87f))){
                QuietAction("Canapé",Icons.Outlined.Refresh){studio("seat")}
            }
            Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(CircleShape).background(night.copy(.87f))){
                QuietAction("Lumière",Icons.Outlined.Refresh){studio("light")}
            }
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(night.copy(.87f))){
                QuietAction("Décor",Icons.Outlined.Refresh){studio("decor")}
            }
        }
        for(side in 0..1){
            val film=films.getOrNull(side)
            val posterMod=Modifier.offset(w*(if(side==0).151f else .718f),h*.127f).width(w*.131f).height(h*.305f)
            if(film!=null)key(film.str("id")){
                PosterVote(film,side,posterMod,people.size>=3 && !film.flag("mine")){vote(film)}
            }else{
                val decoration=data.str(if(side==0)"leftArt" else "rightArt")
                WallFrame(posterMod,side,decoration,data.flag("mine")){decorate(side)}
            }
        }
        // Five real seats: the middle of the sofa, the two armchairs, then the outer cushions.
        val spots=when(visible.size){
            1->listOf(.5f to .65f)
            2->listOf(.382f to .65f,.618f to .65f)
            3->listOf(.174f to .53f,.5f to .65f,.826f to .53f)
            4->listOf(.174f to .53f,.38f to .65f,.62f to .65f,.826f to .53f)
            else->listOf(.174f to .53f,.365f to .65f,.5f to .65f,.635f to .65f,.826f to .53f)
        }
        visible.forEachIndexed{i,person->
            val (x,y)=spots[i]
            val diameter=(w.value*.076f).toInt().coerceIn(26,52)
            Column(Modifier.offset(w*(x-.066f),h*y-diameter.dp/2).width(w*.132f),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(3.dp)){
                Face(person.str("portrait"),person.str("name"),diameter,person.flag("online"))
                Box(Modifier.background(Color(0xE01B1017),CircleShape).padding(horizontal=6.dp,vertical=2.dp)){
                    Short(person.str("name"),if(small)10 else 12)
                }
            }
        }
        MakeRoom(people.filter{!it.flag("self") && it.flag("online")}.map{it.str("name")},
            Modifier.align(Alignment.BottomCenter).size(if(small)82.dp else 126.dp))
        if(titles.size>1)Box(Modifier.align(Alignment.TopEnd).background(night,CircleShape)){
            IconAction("Séance suivante",Icons.Outlined.LiveTv){index=(index+1)%titles.size}
        }
        if(viewers.size>5)Box(Modifier.align(Alignment.BottomEnd).background(night,CircleShape)){
            IconAction("Autres spectateurs",Icons.Outlined.People){start=if(start+5<viewers.size)start+5 else 0}
        }
    }
    if(proposals.isEmpty() && data.flag("mine") && data.str("leftArt").isBlank() && data.str("rightArt").isBlank()){
        Box(Modifier.fillMaxWidth().padding(top=8.dp),contentAlignment=Alignment.Center){
            Short("Clique sur un cadre pour choisir une affiche.",13,muted,false)
        }
    }
    if(proposals.isNotEmpty()){
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),
            verticalAlignment=Alignment.CenterVertically){
            if(proposals.size>2)IconAction("Affiches précédentes",Icons.Outlined.ChevronLeft){wall=if(wall==0)(proposals.lastIndex/2)*2 else wall-2}
            Box(Modifier.weight(1f).padding(vertical=5.dp),contentAlignment=Alignment.Center){
                Short(if(people.size==2)"Départager permet de tirer un titre au sort."
                    else if(people.size<3)"Le vote commence à trois membres."
                    else if(films.all{it.flag("mine")})"Tes amis peuvent voter pour tes propositions."
                    else if(films.any{it.flag("mine")})"Clique sur le film proposé par ton ami pour voter."
                    else if(films.size==1 && films.first().flag("chosen"))"Vote enregistré. Clique à nouveau pour le retirer." else if(films.size==1)"Clique sur l’affiche de gauche pour voter" else "Clique sur une affiche pour voter",12,pale,false)
            }
            if(proposals.size>2)IconAction("Affiches suivantes",Icons.Outlined.ChevronRight){wall=if(wall+2<proposals.size)wall+2 else 0}
        }
    }
}

private val ScreenShape=androidx.compose.foundation.shape.GenericShape{size,_->
    moveTo(0f,0f);lineTo(size.width,0f);lineTo(size.width*.978f,size.height);lineTo(size.width*.022f,size.height);close()
}
private val LeftFrame=androidx.compose.foundation.shape.GenericShape{size,_->
    moveTo(0f,0f);lineTo(size.width*.936f,0f);lineTo(size.width,size.height);lineTo(size.width*.115f,size.height);close()
}
private val RightFrame=androidx.compose.foundation.shape.GenericShape{size,_->
    moveTo(size.width*.064f,0f);lineTo(size.width,0f);lineTo(size.width*.885f,size.height);lineTo(0f,size.height);close()
}

@Composable
private fun BoxScope.ShortOnScreen(title:String,small:Boolean){
    Box(Modifier.align(Alignment.BottomStart).padding(horizontal=12.dp,vertical=7.dp)){
        Short(title,if(small)12 else 15)
    }
}

@Composable
private fun PosterVote(film:JsonObject,side:Int,modifier:Modifier,enabled:Boolean,onVote:()->Unit){
    val title=film.str("title")
    val voted=enabled && film.flag("chosen")
    val source=remember{MutableInteractionSource()}
    val hovered by source.collectIsHoveredAsState()
    val focus by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if(hovered||focus)1.055f else 1f,tween(160))
    val reveal=remember{Animatable(.84f)}
    LaunchedEffect(Unit){reveal.animateTo(1f,tween(340))}
    val shape=if(side==0)LeftFrame else RightFrame
    val name=if(voted)"Retirer mon vote pour $title" else "Voter pour $title"
    val local=posters[title.searchable()]
    val art=film.str("imdb").ifBlank{LocalArtIds.current[filmKey(title)]?:featuredTitles.find{filmKey(it.title)==filmKey(title)}?.id.orEmpty()}
    Box(modifier.graphicsLayer{scaleX=scale*reveal.value;scaleY=scale*reveal.value;rotationZ=(1-reveal.value)*-22}
        .clip(shape).background(night).border(2.dp,if(voted||focus)pink else Color.Transparent,shape)
        .then(if(enabled)Modifier.semantics{contentDescription=name;selected=voted}
            .clickable(interactionSource=source,indication=null,role=Role.Button,onClick=onVote)
            else Modifier.semantics{contentDescription=title}),contentAlignment=Alignment.Center){
        if(local!=null)Still(local,Modifier.matchParentSize())
        else Box(Modifier.padding(6.dp)){Label(title,12,pale,true)}
        posterUrl(art)?.let{AsyncImage(model=it,contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
        if(voted || hovered || focus){
            Box(Modifier.align(Alignment.BottomCenter).padding(4.dp).size(24.dp).background(if(voted)pink else night,CircleShape),contentAlignment=Alignment.Center){
                Glyph(if(voted)Icons.Outlined.Check else Icons.Outlined.Add,16,if(voted)night else pink)
            }
        }
    }
}

@Composable
private fun WallFrame(modifier:Modifier,side:Int,id:String,owner:Boolean,change:()->Unit){
    val source=remember{MutableInteractionSource()}
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val highlight=owner && (hovered || focused)
    val scale by animateFloatAsState(if(highlight)1.05f else 1f,tween(160))
    val caption=if(side==0)"Changer le cadre de gauche" else "Changer le cadre de droite"
    val editable=if(owner)Modifier.semantics{contentDescription=caption}
        .clickable(interactionSource=source,indication=null,role=Role.Button,onClick=change) else Modifier
    val mask=if(side==0)LeftFrame else RightFrame
    Box(modifier.graphicsLayer{scaleX=scale;scaleY=scale}.clip(mask).background(Color.Black).then(editable)
        .border(2.dp,if(highlight)pink else Color.Transparent,mask),contentAlignment=Alignment.Center){
        Still(if(side==0)"miller" else "blade-runner",Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Color(0x700D0713)))
        if(id.isBlank())Glyph(com.nuvio.tv.ui.components.LoungeSeat,32,pink)
        posterUrl(id)?.let{url->
            posters[featuredTitles.find{it.id==id}?.title?.searchable()]?.let{Still(it,Modifier.matchParentSize())}
            AsyncImage(model=url,contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop)
        }
        if(highlight)Box(Modifier.matchParentSize().background(Color.Black.copy(.46f)),contentAlignment=Alignment.Center){
            Glyph(Icons.Outlined.Edit,22,pink)
        }
    }
}

@Composable
internal fun WallGallery(side:Int,current:String,cancel:()->Unit,save:(String)->Unit){
    key(side,current){
        var pick by remember{mutableStateOf(Pick(""))}
        var search by remember{mutableStateOf(false)}
        val position=remember{BringIntoViewRequester()}
        LaunchedEffect(side,pick.id){
            withFrameNanos{}
            position.bringIntoView()
        }
        Column(Modifier.fillMaxWidth().bringIntoViewRequester(position).padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Section(if(side==0)"Cadre de gauche" else "Cadre de droite"){
                QuietAction("Fermer",Icons.Outlined.Close,action=cancel)
            }
            FavoriteEntry(-1,pick,search,{pick=Pick(it);search=true},{pick=it;search=false},"",{},imageRequired=true)
            if(pick.title.isBlank()){
                val options=listOf("tt0816692","tt1160419","tt0083658","tt5687612","tt0066207","tt0892769")
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    options.forEach{id->
                        val title=featuredTitles.find{it.id==id}?.title?:hdArt["hd-"+id]?.title?:id
                        val shape=RoundedCornerShape(10.dp)
                        val source=remember{MutableInteractionSource()}
                        val hover by source.collectIsHoveredAsState()
                        val focus by source.collectIsFocusedAsState()
                        Box(Modifier.weight(1f).aspectRatio(.68f).clip(shape).background(surface)
                            .border(2.dp,if(pick.id==id||current==id||hover||focus)pink else Color.Transparent,shape)
                            .semantics{contentDescription="Choisir "+title}
                            .clickable(interactionSource=source,indication=null,role=Role.Button){pick=Pick(title,id);search=false},contentAlignment=Alignment.Center){
                            Box(Modifier.padding(6.dp)){Label(title,13,pale)}
                            Still("hd-"+id,Modifier.matchParentSize())
                            AsyncImage(model=posterUrl(id),contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                if(pick.id.isNotBlank())Button("Accrocher l’affiche",accent=true,icon=Icons.Outlined.Check){save(pick.id)}
                if(current.isNotBlank())QuietAction("Remettre le logo Lounge",Icons.Outlined.RestartAlt){save("")}
            }
        }
    }
}
