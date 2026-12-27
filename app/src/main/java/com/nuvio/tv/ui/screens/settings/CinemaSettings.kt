package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.tv.data.mediaserver.*
import com.nuvio.tv.data.mediaserver.disk.*

@Composable
internal fun CinemaSettings(first: FocusRequester?, open: (String,String) -> Unit) {
    val state by LoungeLink.state.collectAsState()
    var manual by remember { mutableStateOf(false) }
    var ip by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val start = if (first == null) Modifier else Modifier.focusRequester(first)
    val pink = Color(0xfff8cfdf)
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        com.nawflix.friend.VerificationHeader(when {
            state.code != null -> "confirm"
            state.library != null -> "done"
            state.busy -> "busy"
            else -> "intro"
        }, state.title, state.note)
        if (state.paired) {
            val library = state.library
            if (library != null) {
                val rows = remember(library) { library.groups.sortedBy { it.name.lowercase() }.groupBy { it.kind } }
                rows.forEach { (kind, groups) ->
                    Text(if (kind == ServerMediaKind.SERIES) "Séries" else "Films",color=pink,fontSize=18.sp)
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        items(groups, key={it.key}) { group ->
                            var focused by remember { mutableStateOf(false) }
                            val shape = RoundedCornerShape(8.dp)
                            Column(Modifier.width(108.dp).onFocusChanged { focused=it.isFocused }
                                .clip(shape).background(if(focused) pink else Color.White.copy(.065f))
                                .clickable {
                                    val item = group.title?.let(DiskProvider::titleId) ?: DiskProvider.unknownId(group)
                                    open(ServerItemRef(diskConnectionId(LOUNGE_DISK),item).encode(),kind.contentType)
                                }.padding(4.dp)) {
                                val poster = group.title?.poster
                                if (poster != null) AsyncImage(model=poster,contentDescription=null,
                                    modifier=Modifier.fillMaxWidth().height(138.dp).clip(shape),contentScale=ContentScale.Crop)
                                else Box(Modifier.fillMaxWidth().height(75.dp), contentAlignment=androidx.compose.ui.Alignment.Center) {
                                    Text("Lounge", color=if(focused) Color.Black else pink)
                                }
                                Text(group.name,Modifier.padding(4.dp),fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis,
                                    color=if(focused) Color.Black else Color.White)
                            }
                        }
                    }
                }
            }
            SettingsGroupCard {
                SettingsActionRow("Actualiser", "Vérifier la connexion et les nouveautés", onClick=LoungeLink::refresh,modifier=start)
                SettingsActionRow(if(confirm)"Confirmer la déconnexion" else "Oublier ce PC", "Les vidéos restent sur ton PC.",
                    onClick={ if(confirm) { LoungeLink.forget();confirm=false } else confirm=true })
                if(confirm) SettingsActionRow("Annuler",null,onClick={confirm=false})
            }
        } else if (state.code != null) {
            SettingsGroupCard { SettingsActionRow("Annuler",null,onClick=LoungeLink::forget,modifier=start) }
        } else {
            SettingsGroupCard {
                SettingsActionRow(if(state.busy) "Recherche en cours…" else "Rechercher un PC",
                    "Sur ce réseau uniquement",onClick={if(!state.busy) LoungeLink.search()},modifier=start)
                state.pcs.forEach { pc ->
                    SettingsActionRow("PC  ·  ${pc.id}",pc.ip,onClick={LoungeLink.pair(pc)})
                }
                SettingsActionRow("Saisir une adresse IP",null,onClick={manual=!manual})
            }
            if (manual) {
                var focused by remember { mutableStateOf(false) }
                BasicTextField(ip,{ ip=it.filter { c -> c=='.' || c in '0'..'9' }.take(15) },
                    Modifier.fillMaxWidth().onFocusChanged {focused=it.isFocused}
                        .border(2.dp,if(focused)pink else Color.Gray,RoundedCornerShape(10.dp)).padding(14.dp),
                    textStyle=TextStyle(color=Color.White,fontSize=20.sp),cursorBrush=SolidColor(pink),singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii),
                    decorationBox={ content -> Box { if(ip.isEmpty()) Text("192.168.1.15", color=Color.Gray);content() } })
                SettingsGroupCard { SettingsActionRow("Vérifier cette adresse", null, onClick={LoungeLink.search(ip)}, enabled=ip.isNotEmpty()) }
            }
        }
    }
}
