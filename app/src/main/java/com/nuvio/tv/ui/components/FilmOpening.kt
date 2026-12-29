package com.nuvio.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import android.content.Context
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.core.perf.NawflixPerformance
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.repository.MetaRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** A poster that was just pressed: it grows until it is the page of the film, and comes back to its place. */
object FilmOpening {
    internal class Pressed(val bounds: Rect, val small: String?, val big: String?, val at: Long)

    private const val FRESH_MS = 1_500L
    private const val REST_MS = 450L
    private var pressed: Pressed? = null
    private val imdbId = Regex("tt\\d+")

    /** What the home already knows of the film whose page is opening. */
    private var known: MetaPreview? = null

    fun know(film: MetaPreview) {
        known = film
    }

    fun known(id: String): MetaPreview? = known?.takeIf { it.id == id }

    fun press(place: LayoutCoordinates?, film: MetaPreview, small: String?) {
        know(film)
        pressed = null
        val bounds = place?.takeIf { it.isAttached }?.boundsInRoot() ?: return
        if (bounds.isEmpty) return
        pressed = Pressed(bounds, small, bigPicture(film), System.currentTimeMillis())
    }

    private fun bigPicture(film: MetaPreview): String? = film.background?.takeIf { it.isNotBlank() }
        ?: film.id.takeIf(imdbId::matches)?.let { "https://images.metahub.space/background/medium/$it/img" }

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private var expected: Job? = null

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Pages {
        fun metas(): MetaRepository
    }

    /** The focus rests on [film]: its page may be opened next, so its text and large picture are made ready. */
    fun expect(context: Context, film: MetaPreview) {
        expected?.cancel()
        val app = context.applicationContext
        expected = scope.launch {
            delay(REST_MS)
            // The repository keeps the page, and shares the request with the page when it opens before the answer.
            if (imdbId.matches(film.id)) launch(Dispatchers.IO) {
                runCatching {
                    EntryPointAccessors.fromApplication(app, Pages::class.java).metas()
                        .getMetaFromAllAddons(film.apiType, film.id).first { it !is NetworkResult.Loading }
                }
            }
            if (NawflixPerformance.extreme) return@launch
            val big = bigPicture(film) ?: return@launch
            val screen = app.resources.displayMetrics
            SingletonImageLoader.get(app).enqueue(bigRequest(app, big, screen.widthPixels, screen.heightPixels))
        }
    }

    /** Light devices: the same smaller picture as the page of the film, so it is only read once. */
    internal fun bigRequest(context: Context, url: String, width: Int, height: Int): ImageRequest {
        val light = NawflixPerformance.potato
        return ImageRequest.Builder(context).data(url).crossfade(false)
            .size((if (light) minOf(width, 1280) else width).coerceAtLeast(1), (if (light) minOf(height, 720) else height).coerceAtLeast(1))
            .build()
    }

    internal fun latest(): Pressed? = pressed?.takeIf { System.currentTimeMillis() - it.at < FRESH_MS }

    /** What the page of the film can show before it is loaded. */
    fun picture(): String? = if (Glass.old) null else latest()?.big

    internal val moves: Boolean get() = Glass.on
}

/** Keeps where a poster is, for [FilmOpening.press]. Not a state: moving a poster redraws nothing. */
class PosterPlace {
    var coordinates: LayoutCoordinates? = null
}

@Composable
fun rememberPosterPlace(): PosterPlace = remember { PosterPlace() }

fun Modifier.posterPlace(place: PosterPlace): Modifier = composed { onGloballyPositioned { place.coordinates = it } }

private val Settle = CubicBezierEasing(.2f, 0f, 0f, 1f)
private const val GROW_MS = 420
private const val SHRINK_MS = 340

/** Above the pages. [route] is the page on screen. */
@Composable
fun FilmOpeningLayer(route: String?) {
    if (!FilmOpening.moves) return
    var before by remember { mutableStateOf(route) }
    // The poster the open page came from, and the page that poster is on.
    var origin by remember { mutableStateOf<Pair<FilmOpening.Pressed, String?>?>(null) }
    var move by remember { mutableStateOf<Move?>(null) }

    if (route != before) {
        val left = before
        before = route
        val opens = route.isFilm() && !left.isFilm()
        val closes = left.isFilm() && !route.isFilm()
        if (opens) {
            val film = FilmOpening.latest()
            origin = film?.let { it to left }
            move = film?.let { Move(it, opening = true) }
        } else if (closes) {
            move = origin?.takeIf { it.second == route }?.let { Move(it.first, opening = false) }
            if (move != null) origin = null
        } else {
            move = null
        }
    }
    val current = move ?: return
    key(current) { MovingPoster(current) { if (move === current) move = null } }
}

private class Move(val film: FilmOpening.Pressed, val opening: Boolean)

private fun String?.isFilm() = this?.startsWith("detail/") == true

@Composable
private fun MovingPoster(move: Move, onDone: () -> Unit) {
    val film = move.film
    val open = remember { Animatable(if (move.opening) 0f else 1f) }
    val shown = remember { Animatable(if (move.opening) 1f else 0f) }
    val bigShown = remember { Animatable(0f) }
    var bigReady by remember { mutableStateOf(false) }
    val screen = LocalWindowInfo.current.containerSize
    val context = LocalContext.current
    val light = NawflixPerformance.potato

    LaunchedEffect(Unit) {
        if (move.opening) {
            launch {
                snapshotFlow { bigReady }.first { it }
                if (light) bigShown.snapTo(1f) else bigShown.animateTo(1f, tween(200))
            }
            open.animateTo(1f, tween(GROW_MS, easing = Settle))
            // The page is behind: a moment for its picture, then it takes over.
            withTimeoutOrNull(700) { snapshotFlow { bigShown.value }.first { it >= 1f } }
            shown.animateTo(0f, tween(220))
        } else {
            launch { shown.animateTo(1f, tween(90)) }
            launch { bigShown.snapTo(1f); bigShown.animateTo(0f, tween(SHRINK_MS - 80, delayMillis = 60)) }
            open.animateTo(0f, tween(SHRINK_MS, easing = Settle))
            shown.animateTo(0f, tween(80))
        }
        onDone()
    }

    val bigRequest = remember(film.big, screen) {
        film.big?.let { FilmOpening.bigRequest(context, it, screen.width, screen.height) }
    }
    val smallRequest = remember(film.small) {
        ImageRequest.Builder(context).data(film.small ?: film.big).crossfade(false)
            .size(film.bounds.width.roundToInt().coerceAtLeast(1), film.bounds.height.roundToInt().coerceAtLeast(1)).build()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        Box(
            Modifier
                .layout { measurable, constraints ->
                    // From the place of the poster to the whole screen.
                    val t = open.value
                    val left = film.bounds.left * (1f - t)
                    val top = film.bounds.top * (1f - t)
                    val width = film.bounds.width + (constraints.maxWidth - film.bounds.width) * t
                    val height = film.bounds.height + (constraints.maxHeight - film.bounds.height) * t
                    val placeable = measurable.measure(
                        Constraints.fixed(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(left.roundToInt(), top.roundToInt()) }
                }
                .graphicsLayer {
                    clip = true
                    shape = RoundedCornerShape((12f * (1f - open.value)).dp)
                }
                .background(Color(0xFF16171C))
        ) {
            AsyncImage(smallRequest, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (bigRequest != null) AsyncImage(
                model = bigRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = bigShown.value },
                onSuccess = { bigReady = true },
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd
            )
        }
    }
}
