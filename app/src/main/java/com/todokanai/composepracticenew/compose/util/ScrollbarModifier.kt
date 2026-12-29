package com.todokanai.composepracticenew.compose.util

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val THUMB_COLOR = Color.Gray.copy(alpha = 0.6f)
private val THUMB_WIDTH = 8.dp
private const val MIN_THUMB_HEIGHT_FRACTION = 0.05f

private data class ScrollMetrics(
    val firstVisibleItemHeight: Float,
    val scrollableHeight: Float,
    val thumbHeightFraction: Float
)

private fun LazyListState.computeScrollMetrics(): ScrollMetrics? {
    val info = layoutInfo
    val visibleItems = info.visibleItemsInfo
    val totalItems = info.totalItemsCount
    if (visibleItems.isEmpty() || totalItems <= 0) return null
    val firstVisibleItemHeight = visibleItems.first().size.toFloat()
    if (firstVisibleItemHeight <= 0f) return null
    val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val contentHeight = totalItems * firstVisibleItemHeight + info.beforeContentPadding + info.afterContentPadding
    val scrollableHeight = (contentHeight - viewportHeight).coerceAtLeast(1f)
    val thumbHeightFraction = (visibleItems.size.toFloat() / totalItems)
        .coerceIn(MIN_THUMB_HEIGHT_FRACTION, 1f)
    return ScrollMetrics(firstVisibleItemHeight, scrollableHeight, thumbHeightFraction)
}

fun Modifier.verticalScrollbar(state: LazyListState): Modifier = this
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)

            val metricsAtDown = state.computeScrollMetrics()
            if (metricsAtDown == null || metricsAtDown.thumbHeightFraction >= 1f) return@awaitEachGesture

            down.consume()
            var lastY = down.position.y

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.find { it.id == down.id } ?: break
                if (!change.pressed) break

                val dragDeltaY = change.position.y - lastY
                lastY = change.position.y
                change.consume()

                val metrics = state.computeScrollMetrics() ?: break
                if (metrics.thumbHeightFraction >= 1f) break
                val thumbTrackHeight = (size.height * (1f - metrics.thumbHeightFraction)).coerceAtLeast(1f)

                state.dispatchRawDelta(dragDeltaY * metrics.scrollableHeight / thumbTrackHeight)
            }
        }
    }
    .drawWithContent {
        drawContent()
        val thumbWidthPx = THUMB_WIDTH.toPx()

        val metrics = state.computeScrollMetrics() ?: return@drawWithContent
        if (metrics.thumbHeightFraction >= 1f) return@drawWithContent

        val scrolledHeight = state.firstVisibleItemIndex * metrics.firstVisibleItemHeight + state.firstVisibleItemScrollOffset
        val scrollProgress = (scrolledHeight / metrics.scrollableHeight).coerceIn(0f, 1f)

        val thumbHeight = size.height * metrics.thumbHeightFraction
        val thumbOffset = (size.height - thumbHeight) * scrollProgress

        drawRect(
            color = THUMB_COLOR,
            topLeft = Offset(x = size.width - thumbWidthPx, y = thumbOffset),
            size = Size(width = thumbWidthPx, height = thumbHeight)
        )
    }
