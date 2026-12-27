package com.nuvio.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// Original Lounge lettering. The seat is shared by the sidebar, the player and the wordmark.
internal const val SEAT = "M8 28 C7 12 13 6 31 6 C49 6 56 10 56 27 C50 26 45 30 44 38 C37 37 26 37 20 38 C19 31 15 26 8 28 Z M20 20 C17 20 17 29 20 29 C23 29 23 20 20 20 Z M43 20 C40 20 40 29 43 29 C46 29 46 20 43 20 Z M28 27 C26 25 24 27 25 29 C29 34 35 34 38 29 C39 26 37 25 35 27 C34 29 30 29 28 27 Z M3 42 C1 36 3 31 9 31 C15 30 17 36 17 42 C25 40 39 40 47 42 C47 34 51 30 56 31 C62 32 63 36 61 43 L59 51 Q58 55 54 55 L54 58 Q54 61 51 61 L47 61 Q44 61 44 58 L44 56 L20 56 L20 58 Q20 61 17 61 L13 61 Q10 61 10 58 L10 55 Q5 55 4 50 Z"
private const val LETTERS = "M90 10 C86 23 82 40 81 49 C88 47 95 47 102 49 M127 32 C126 22 107 23 106 40 C105 55 124 54 128 38 C129 34 129 30 126 27 M143 26 C141 34 134 50 146 50 C155 50 159 38 162 26 L157 49 M176 26 L171 49 C174 35 182 24 190 26 C202 28 188 46 194 49 M227 29 C222 20 205 27 205 42 C205 55 222 51 228 33 L229 26 L223 54 C220 68 206 70 200 62 M241 38 C251 39 266 34 262 27 C257 18 239 27 240 42 C240 54 255 51 263 46"

val LoungeSeat: ImageVector by lazy {
    ImageVector.Builder("Lounge",24.dp,24.dp,64f,64f)
        .addPath(pathData=PathParser().parsePathString(SEAT).toNodes(),
            pathFillType=PathFillType.EvenOdd,fill=SolidColor(Color.Black))
        .build()
}

private val chairPath by lazy { PathParser().parsePathString(SEAT).toPath().apply { fillType=PathFillType.EvenOdd } }
private val lettersPath by lazy { PathParser().parsePathString(LETTERS).toPath() }

@Composable
fun LoungeWordmark(color:Color,modifier:Modifier=Modifier) {
    Canvas(modifier.aspectRatio(270f/74f).semantics{ contentDescription="Lounge"; heading() }){
        val k=minOf(size.width/270f,size.height/74f)
        scale(k,k,Offset.Zero){
            translate(0f,2f){drawPath(chairPath,color)}
            drawPath(lettersPath,color,style=Stroke(9.6f,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}

val LocalOpenLounge=androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?>{null}

@Composable
fun LoungeLetters(modifier:Modifier){
    Canvas(modifier.aspectRatio(200f/74f)){
        val k=minOf(size.width/200f,size.height/74f)
        scale(k,k,Offset.Zero){
            translate(-70f,0f){
                drawPath(lettersPath,Color(0xfff8cfdf),style=Stroke(9.6f,cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
        }
    }
}
