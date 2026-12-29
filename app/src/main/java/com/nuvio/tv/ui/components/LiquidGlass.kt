package com.nuvio.tv.ui.components

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nuvio.tv.core.perf.NawflixPerformance
import kotlin.math.ceil

/** The picture a pane of glass has behind it: a still image, so that the pane is only drawn again when it changes. */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer, internal val cachePanes: Boolean) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var filled by mutableStateOf(false)

    // Keep the modifier stable across recompositions. Only source invalidations (Coil, size,
    // theme, etc.) should reach record, not redraws of the surrounding page.
    internal val source = Modifier
        .onGloballyPositioned { origin = it.positionInWindow() }
        .graphicsLayer()
        .drawWithContent {
            val whole = this
            layer.record { whole.drawContent() }
            filled = true
            drawLayer(layer)
        }
}

/** The picture behind the page being drawn, for the bar and the buttons placed on it. */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(cachePanes: Boolean = false): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer, cachePanes) { GlassBackdrop(layer, cachePanes) }
}

object Glass {
    private const val PREFS = "nawflix_interface"
    private const val OLD_INTERFACE = "old"

    /** The interface from before the glass, kept for those who prefer it. It is frozen: new looks only go to the other one. */
    var old by mutableStateOf(false)
        private set

    fun init(context: Context) {
        val app = context.applicationContext ?: context
        old = runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(OLD_INTERFACE, false)
        }.getOrDefault(false)
    }

    fun chooseOld(context: Context, value: Boolean) {
        old = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(OLD_INTERFACE, value).apply()
    }

    /** The extreme mode puts looks last. */
    val on: Boolean get() = !NawflixPerformance.extreme && !old

    /** Bending a picture needs Android 13; before that a pane is simply translucent. */
    val bends: Boolean get() = on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/** The tint of a dark pane, for pages with no picture behind: the words stay easy to read. */
val DarkGlass = Color(0xFF201F26)

/** The main button at rest: deep pink glass under white words. The clear pink is kept for the button that has the focus. */
val CandyRest = Color(0xFF8A4F66).copy(alpha = .58f)

/** Makes this content the picture behind the glass. */
fun Modifier.glassSource(backdrop: GlassBackdrop?): Modifier =
    if (backdrop == null || !Glass.bends) this else then(backdrop.source)

/** A pane of glass under this content. */
fun Modifier.liquidGlass(
    radius: Dp,
    backdrop: GlassBackdrop?,
    tint: Color = Color(0xFF4A4656).copy(alpha = .30f)
): Modifier = if (!Glass.on) this else composed {
    var place by remember { mutableStateOf(Offset.Zero) }
    // A layer around and a layer inside: neither the page nor the content makes the glass be worked out again.
    onGloballyPositioned { place = it.positionInWindow() }.graphicsLayer().drawWithCache {
        val corner = radius.toPx().coerceAtMost(size.minDimension / 2)
        val line = 1.dp.toPx()
        // Without a picture to bend, a dense tint is the colour of the pane itself.
        val body = if (tint.alpha < .5f) Brush.verticalGradient(listOf(Color.White.copy(alpha = .17f), Color.White.copy(alpha = .09f)))
        else Brush.verticalGradient(listOf(lerp(tint, Color.White.copy(alpha = tint.alpha), .16f), tint))
        val rim = Brush.linearGradient(
            0f to Color.White.copy(alpha = .42f),
            .45f to Color.White.copy(alpha = .08f),
            1f to Color.White.copy(alpha = .22f)
        )
        val pane = if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && size.minDimension > 0f) {
            glassEffect(size, corner, line, tint)?.asComposeRenderEffect()?.let { effect ->
                obtainGraphicsLayer().apply { renderEffect = effect }
            }
        } else {
            null
        }
        // Keep the filtered pixels, not the animated focus or the text, in a pane-sized HWUI layer.
        // Its child is live: a new picture or a change in its opacity still invalidates the pane.
        val filtered = if (pane != null && backdrop?.cachePanes == true) {
            obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
        } else null
        // drawLayer keeps a live reference to the source, including its image and alpha changes.
        // Only a new pane or a different crop needs a new display list for the effect.
        var recordedAt: Offset? = null
        onDrawBehind {
            if (pane != null && backdrop != null && backdrop.filled) {
                val shift = backdrop.origin - place
                if (recordedAt != shift) {
                    val bounds = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
                    pane.record(size = bounds) {
                        drawRect(Color(0xFF0D0D0D))
                        translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
                    }
                    filtered?.record(size = bounds) { drawLayer(pane) }
                    recordedAt = shift
                }
                drawLayer(filtered ?: pane)
            } else {
                drawRoundRect(body, cornerRadius = CornerRadius(corner))
                drawRoundRect(
                    rim,
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius((corner - line / 2).coerceAtLeast(0f)),
                    style = Stroke(line)
                )
            }
        }
    }.graphicsLayer()
}

private const val GLASS = """
uniform shader picture;
uniform float2 size;
uniform float radius;
uniform float unit;
uniform float4 tint;

// Distance to the edge of the pane, negative inside.
float edge(float2 p) {
    float2 q = abs(p) - size * 0.5 + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
}

float noise(float2 p) {
    float3 q = fract(float3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

half4 main(float2 xy) {
    float2 p = xy - size * 0.5;
    float d = edge(p);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);

    float2 slope = float2(
        edge(p + float2(1.0, 0.0)) - edge(p - float2(1.0, 0.0)),
        edge(p + float2(0.0, 1.0)) - edge(p - float2(0.0, 1.0)));
    float2 n = slope / max(length(slope), 0.0001);

    // Rounded like a drop: flat in the middle, falling off faster and faster towards the edge.
    float bevel = min(18.0 * unit, min(size.x, size.y) * 0.42);
    float u = 1.0 - clamp(-d / bevel, 0.0, 1.0);
    float curve = 1.0 - sqrt(max(1.0 - u * u, 0.0));
    float facing = dot(n, float2(-0.5547, -0.8321));

    // Near the edge we see what lies further in, each colour a little differently.
    float3 c;
    if (curve == 0.0) {
        c = picture.eval(xy).rgb;
    } else {
        float2 bend = n * curve * bevel * 1.5;
        c = float3(
            picture.eval(xy - bend * 0.90).r,
            picture.eval(xy - bend).g,
            picture.eval(xy - bend * 1.12).b);
    }

    float grey = dot(c, float3(0.2126, 0.7152, 0.0722));
    c = max(mix(float3(grey), c, 1.4), float3(0.0));
    // Bright pictures are held back so that white words stay readable.
    c *= 1.0 - 0.40 * smoothstep(0.30, 1.0, grey);
    c = mix(c, tint.rgb, tint.a);

    float line = smoothstep(-1.9 * unit, -0.35 * unit, d);
    float lit = max(facing, 0.0);
    float back = max(-facing, 0.0);
    c += 0.045 * (1.0 - smoothstep(-0.5, 0.35, p.y / size.y));
    c += curve * (0.04 + 0.13 * lit + 0.07 * back);
    c += line * (0.10 + 0.70 * lit * lit + 0.35 * back * back * back);
    c += (noise(floor(xy)) - 0.5) * 0.05;
    c = clamp(c, float3(0.0), float3(1.0));
    return half4(half3(c), 1.0) * half(cover);
}
"""

/** Null where the graphics engine refuses it: the pane is then plain. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun glassEffect(size: Size, corner: Float, unit: Float, tint: Color): RenderEffect? = runCatching {
    val shader = RuntimeShader(GLASS).apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("radius", corner)
        setFloatUniform("unit", unit)
        setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
    }
    RenderEffect.createChainEffect(
        RenderEffect.createRuntimeShaderEffect(shader, "picture"),
        RenderEffect.createBlurEffect(unit * 4f, unit * 4f, Shader.TileMode.CLAMP)
    )
}.getOrNull()
