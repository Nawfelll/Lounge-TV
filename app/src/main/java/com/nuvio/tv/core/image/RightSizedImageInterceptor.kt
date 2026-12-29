package com.nuvio.tv.core.image

import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.size.Dimension
import kotlin.math.ceil
import kotlin.math.max

/**
 * Asks the image hosts for the smallest picture that still fills its place on screen.
 *
 * Metahub's "medium" backdrop is a 1920x1080 file of 300 to 900 KB, used for posters about 370 px wide:
 * the "small" one looks the same there, weighs 10 to 30 KB and is decoded many times faster.
 *
 * This runs for every image of the app. A picture that does not exist in the smaller size is loaded as before.
 */
class RightSizedImageInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data.takeIf { request.diskCacheKey == null }?.toString()
        val width = (chain.size.width as? Dimension.Pixels)?.px
        val height = (chain.size.height as? Dimension.Pixels)?.px
        if (url == null || width == null || height == null) return chain.proceed()
        val lighter = rightSizedImageUrl(url, width, height)
        if (lighter == url) return chain.proceed()
        val result = chain.withRequest(request.newBuilder().data(lighter).build()).proceed()
        return if (result is ErrorResult) chain.proceed() else result
    }
}

private val metahub = Regex("""(https?://(?:images|live)\.metahub\.space/)(background|poster)/(large|medium)(/[^/?#]+/img)""")
private val tmdb = Regex("""(https?://image\.tmdb\.org/t/p/)(original|w\d+)(/[^/?#]+\.(?:jpe?g|png|webp))""", RegexOption.IGNORE_CASE)
private val tmdbWidths = intArrayOf(185, 300, 342, 500, 780, 1280)

/** [width] and [height]: the place to fill, in pixels. Never answers a larger picture than [url]. */
internal fun rightSizedImageUrl(url: String, width: Int, height: Int): String {
    if (width <= 0 || height <= 0) return url
    metahub.matchEntire(url)?.let { match ->
        val (host, kind, size, rest) = match.destructured
        val lighter = if (kind == "background") {
            if (widthToFill(width, height, LANDSCAPE) <= 480) "small" else size
        } else {
            val needed = widthToFill(width, height, PORTRAIT)
            if (needed <= 300) "small" else if (needed <= 500) "medium" else size
        }
        return "$host$kind/$lighter$rest"
    }
    tmdb.matchEntire(url)?.let { match ->
        val (host, size, rest) = match.destructured
        // The address does not tell a poster from a backdrop. Only w500 in an upright place is surely upright.
        val upright = size == "w500" && height > width
        val needed = widthToFill(width, height, if (upright) PORTRAIT else LANDSCAPE)
        val current = size.drop(1).toIntOrNull() ?: Int.MAX_VALUE
        tmdbWidths.firstOrNull { it >= needed && it < current }?.let { return "${host}w$it$rest" }
        // "original" is often a 4K file. A full HD screen gets the full HD one, when the place has its shape.
        val fullHd = current == Int.MAX_VALUE && needed <= 1920 && width * 9 in height * 15..height * 17
        return if (fullHd) "${host}w1920_and_h1080_bestv2$rest" else url
    }
    return url
}

private const val LANDSCAPE = 16f / 9f
private const val PORTRAIT = 2f / 3f

private fun widthToFill(width: Int, height: Int, ratio: Float): Int = max(width, ceil(height * ratio).toInt())
