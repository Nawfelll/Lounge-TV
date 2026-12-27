package com.nawflix.friend

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import com.nuvio.tv.ui.components.liquidGlass

internal const val friendDomain = "awflix--uo"
internal val night = Color(0xFF141318)
internal val trustedHosts = setOf("images.squarespace-cdn.com","static.tvmaze.com","ik.imagekit.io","lumiere-a.akamaihd.net")
internal data class PortraitSet(val pairs: List<JsonObject>, val urls: Map<String,String>) {
    fun find(id: String) = pairs.firstOrNull { it.str("id") == id }
}
private var cache by mutableStateOf<PortraitSet?>(null)
internal val LocalPortraits = staticCompositionLocalOf { PortraitSet(emptyList(),emptyMap()) }

@Composable
internal fun Portraits(showRetry:Boolean=true,content: @Composable () -> Unit) {
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        if (cache != null) return@LaunchedEffect
        failed = false
        try {
            cache = withContext(Dispatchers.IO) {
                val url = URL("https://nawflix-duo.$friendDomain.workers.dev/duos-v2.json")
                val conn = url.openConnection() as HttpURLConnection
                try {
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 8000
                    conn.readTimeout = 10000
                    check(conn.responseCode == 200)
                    val value = conn.inputStream.bufferedReader().use { r ->
                        val buf = CharArray(262144)
                        var n = 0
                        while (n < buf.size) {
                            val got = r.read(buf,n,buf.size-n)
                            if (got < 0) break
                            n += got
                        }
                        check(n < buf.size)
                        Json.parseToJsonElement(String(buf,0,n)).jsonObject
                    }
                    val urls = value.getValue("heads").jsonObject.mapValues { it.value.jsonPrimitive.content }.filterValues {
                        val uri = URL(it)
                        uri.protocol == "https" && uri.host in trustedHosts && uri.userInfo == null && uri.port == -1
                    }
                    PortraitSet(value.rows("list").filter { it.str("first") in urls && it.str("second") in urls },urls)
                } finally { conn.disconnect() }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    if (failed && showRetry) Button("Recharger les portraits") { attempt++ }
    CompositionLocalProvider(LocalPortraits provides (cache ?: LocalPortraits.current)) { content() }
}

internal fun Modifier.friendGlass(radius: Int = 20) =
    liquidGlass(radius.dp,backdrop = null,tint = Color(0xFF3B323F).copy(alpha=.35f))

@Composable
internal fun Short(text: String, size: Int = 15, color: Color = Color.White, strong: Boolean = true) {
    BasicText(text,maxLines = 1,overflow = TextOverflow.Ellipsis,style = TextStyle(fontFamily=androidx.compose.material3.MaterialTheme.typography.bodyLarge.fontFamily,
        color = color,fontWeight = if(strong) FontWeight.SemiBold else FontWeight.Normal,fontSize = size.sp,lineHeight = (size+4).sp))
}

internal data class PortraitCrop(val key:String,val film:String,val label:String,val x:Float,val y:Float,val width:Float)
internal val loungePortraits=listOf(
    PortraitCrop("soleil70","hd-tt0066207","La princesse",.49f,.31f,4.2f),
    PortraitCrop("lune70","ane","Peau d’Âne",.612f,.435f,3.55f),
    PortraitCrop("fleabag16","hd-tt5687612","Fleabag",.506f,.224f,4.0f),
    PortraitCrop("deckard82","hd-tt0083658","Rick Deckard",.50f,.47f,3.7f),
    PortraitCrop("roy82","hd-tt0083658","Roy Batty",.653f,.373f,4.7f),
    PortraitCrop("nankin25","hd-tt36598036","Nankin · 1",.50f,.29f,6.3f),
    PortraitCrop("studio25","hd-tt36598036","Nankin · 2",.336f,.21f,6.3f)
)
@Composable
internal fun Face(image: String, name: String, size: Int = 50, online: Boolean = false) {
    val url = LocalPortraits.current.urls[image]
    Box(Modifier.size(size.dp)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF44333E))
            .border(1.dp,Color.White.copy(.24f),CircleShape),contentAlignment = Alignment.Center) {
            Label(name.take(1).dropLastWhile{it.isHighSurrogate()}.uppercase(),(size/3).coerceIn(12,28),pink,true)
            loungePortraits.find{it.key==image}?.let{ art->
                val width=size*art.width
                val height=width*9f/16f
                Still(art.film,Modifier.offset(((.5f-art.x)*width).dp,((.5f-art.y)*height).dp).requiredSize(width.dp,height.dp))
            }
            if (url != null) AsyncImage(model = url,contentDescription = name,modifier = Modifier.fillMaxSize(),
                alignment = BiasAlignment(0f,-.5f),contentScale = ContentScale.Crop)
        }
        if (online) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).background(Color(0xFF8FDFAD),CircleShape).border(2.dp,night,CircleShape))
    }
}

@Composable
internal fun Tile(modifier: Modifier, selected: Boolean = false, click: () -> Unit, content: @Composable RowScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    val hover by interactions.collectIsHoveredAsState()
    val lit = focused || hover
    val level by animateFloatAsState(if (lit) 1f else 0f, tween(145))
    Row(modifier.onFocusChanged { focused = it.hasFocus }
        .clip(field)
        .background(if (selected) pink.copy(.14f) else Color.White.copy(.035f+level*.06f))
        .border(if (focused) 2.dp else 1.dp,when {
            focused -> pink
            selected -> pink.copy(.52f)
            else -> Color.White.copy(level*.14f)
        },field).clickable(interactionSource = interactions,indication = null,onClick = click)
        .padding(13.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content)
}

internal fun String.searchable() = Normalizer.normalize(lowercase(),Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"),"").replace(Regex("[^a-z0-9]+")," ").trim()

internal fun JsonObject.head(me: Boolean): String = if (me) str("first") else str("second")
internal fun JsonObject.role(me: Boolean): String = if (me) str("left") else str("right")
internal fun JsonObject.fullName() = str("left")+" et "+str("right")

@Composable
internal fun TextAction(text: String, selected: Boolean = false, action: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val hover by interaction.collectIsHoveredAsState()
    val color = if(selected) pink else if(focused || hover) Color.White else muted
    Box(Modifier.onFocusChanged { focused = it.hasFocus }.clip(RoundedCornerShape(10.dp))
        .background(Color.White.copy(if(focused || hover) .13f else 0f))
        .border(1.dp,if (focused) pink else Color.Transparent,RoundedCornerShape(10.dp))
        .clickable(interactionSource = interaction,indication = null,onClick = action)
        .padding(horizontal = 8.dp,vertical = 9.dp)) { Short(text,14,color) }
}

// Use the active profile's existing storage namespace. Never use an e-mail address as an avatar key.
private val portraitChanges=mutableStateMapOf<String,String>()
internal fun storePortrait(account:String?,portrait:String,save:(String,String)->Unit){
    if(account==null)return
    val slot="portrait_"+friendStore(account)
    if(portraitChanges[slot]==portrait)return
    save(slot,portrait)
    portraitChanges[slot]=portrait
}

@Composable
internal fun MenuPortrait(owner:String,name:String,size:Int,load:(String)->String?):Boolean{
    val slot="portrait_"+friendStore(owner)
    val saved=portraitChanges[slot]?:remember(slot){load(slot).orEmpty()}
    if(saved.isEmpty())return false
    if(loungePortraits.any{it.key==saved})Face(saved,name,size)
    else Portraits(showRetry=false){Face(saved,name,size)}
    return true
}
