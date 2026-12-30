package com.nawflix.friend

import com.nuvio.tv.core.party.*
import com.nuvio.tv.ui.components.liquidGlass
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.*

import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal val pink = com.nuvio.tv.ui.theme.NuvioPrimitives.rose500
private val ink = Color(0xFF17131A)
internal val muted = Color(0xFFB7B3BF)
private val pill = RoundedCornerShape(28.dp)
internal val field = RoundedCornerShape(14.dp)

@Composable
internal fun Label(text: String, size: Int = 15, color: Color = muted, bold: Boolean = false) {
    BasicText(text, style = TextStyle(fontFamily=MaterialTheme.typography.bodyLarge.fontFamily, color = color, fontSize = size.sp, lineHeight = (size + 5).sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal))
}

@Composable
internal fun Button(text:String,modifier:Modifier=Modifier,accent:Boolean=false,icon:ImageVector?=null,click:()->Unit){
    var focus by remember{mutableStateOf(false)}
    val source=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
    val hover by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val fill by androidx.compose.animation.animateColorAsState(when{
        focus||hover->pink.copy(if(pressed).74f else .9f)
        accent&&com.nuvio.tv.ui.components.Glass.on->Color.Transparent
        accent->com.nuvio.tv.ui.components.CandyRest
        else->Color.White.copy(.09f)
    },androidx.compose.animation.core.tween(130))
    val foreground=if(focus||hover) ink else Color.White
    Row(modifier.onFocusChanged{focus=it.isFocused}
        .then(if(accent)Modifier.liquidGlass(28.dp,null,com.nuvio.tv.ui.components.CandyRest) else Modifier).clip(pill).drawBehind{drawRect(fill)}
        .border(2.dp,if(focus)Color.White else Color.Transparent,pill)
        .clickable(interactionSource=source,indication=null,role=Role.Button,onClick=click)
        .padding(horizontal=if(LocalSmall.current)14.dp else 18.dp,vertical=11.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        if(icon!=null)Glyph(icon,18,foreground)
        Label(text,14,foreground,true)
    }
}

@Composable
internal fun Entry(value: String, hint: String, limit: Int, update: (String) -> Unit) {
    var focus by remember { mutableStateOf(false) }
    BasicTextField(value, { update(it.take(limit).dropLastWhile { c->c.isHighSurrogate() }) },
        modifier = Modifier.fillMaxWidth().semantics{contentDescription=hint}.onFocusChanged { focus = it.hasFocus }
            .background(Color.White.copy(.065f),field)
            .border(if (focus) 2.dp else 1.dp, if (focus) pink else Color.White.copy(.14f),field)
            .padding(horizontal = 16.dp,vertical = 12.dp),
        textStyle = TextStyle(fontFamily=MaterialTheme.typography.bodyLarge.fontFamily, color = Color.White,fontSize = 16.sp),singleLine = true,
        cursorBrush = SolidColor(pink), decorationBox = { input ->
            Box { if (value.isEmpty()) Label(hint); input() }
        })
}

@Composable
@Suppress("DEPRECATION")
internal fun InvitationCode(code: String) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var status by remember(code) { mutableStateOf("") }
    LaunchedEffect(status) { if (status.isNotEmpty()) { delay(3000); status="" } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val handle=isHandle(code)
        val label=if(handle)code else code.chunked(4).joinToString("  ")
        Box(Modifier.weight(1f,fill=false)){
            Label(label,if(LocalSmall.current||code.length>21)18 else 24,pink,true)
        }
        if (handle || code.startsWith("D") || code.startsWith("F") || code.startsWith("N") || code.startsWith("G")) QuietAction(status.ifEmpty { "Copier" },Icons.Outlined.ContentCopy) {
            status = runCatching { clipboard.setText(androidx.compose.ui.text.AnnotatedString(code)) }
                .fold({ "Copié" },{ "Copie indisponible" })
        }
    }
}
