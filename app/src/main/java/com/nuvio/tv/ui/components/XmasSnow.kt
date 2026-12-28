package com.nuvio.tv.ui.components

import kotlin.random.Random
import kotlin.math.sin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Calendar

/** Christmas decorations hang from the 1st of December to the 6th of January. */
internal fun isChristmasSeason(): Boolean {
    val today = Calendar.getInstance()
    val month = today.get(Calendar.MONTH)
    return month == Calendar.DECEMBER || (month == Calendar.JANUARY && today.get(Calendar.DAY_OF_MONTH) <= 6)
}

/** One flake: where it starts, how big it is and how fast it falls. */
private class Flake(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val depth = random.nextFloat()
    val phase = random.nextFloat() * 6.28f
}

/** A few flakes falling slowly over the page. They take neither the focus nor a click. */
@Composable
fun XmasSnow(modifier: Modifier = Modifier) {
    if (!remember { isChristmasSeason() }) return
    val flakes = remember { List(26) { Flake(Random(it * 7919 + 17)) } }
    val seconds = remember { mutableFloatStateOf(0f) }
    // Slow enough for 20 steps a second: the rest of the time is left to the page.
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            delay(40L)
            val now = withFrameNanos { it }
            seconds.floatValue += ((now - last) / 1e9f).coerceAtMost(.2f)
            last = now
        }
    }
    // Its own layer: only the flakes are drawn again.
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        val time = seconds.floatValue
        flakes.forEach { flake ->
            // The near ones are bigger, brighter and faster.
            val radius = (1.1f + 1.5f * flake.depth).dp.toPx()
            val fall = (13f + 17f * flake.depth).dp.toPx() * time
            val y = (flake.y * size.height + fall) % (size.height + 4 * radius) - 2 * radius
            val x = flake.x * size.width + sin(time * .6f + flake.phase) * 9.dp.toPx()
            drawCircle(Color.White.copy(alpha = .28f + .37f * flake.depth), radius, Offset(x, y))
        }
    }
}
