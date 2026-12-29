package com.nuvio.tv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal fun Constraints.fractionalWidth(fraction: Float): Constraints {
    if (!hasBoundedWidth) return this
    val width = (maxWidth * fraction).roundToInt().coerceIn(minWidth, maxWidth)
    return copy(minWidth = width, maxWidth = width)
}

// Read the animation during measurement, preserving the child's actual size and corner radius.
internal fun Modifier.animatedFillMaxWidth(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val child = measurable.measure(constraints.fractionalWidth(fraction()))
    layout(child.width, child.height) { child.place(0, 0) }
}

internal fun Modifier.animatedHeight(
    height: () -> Dp,
    bottomPadding: () -> Dp = { 0.dp }
): Modifier = layout { measurable, constraints ->
    val total = height().roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val inner = (total - bottomPadding().roundToPx()).coerceAtLeast(0)
    val child = measurable.measure(constraints.copy(minHeight = inner, maxHeight = inner))
    layout(child.width, total) { child.place(0, 0) }
}
