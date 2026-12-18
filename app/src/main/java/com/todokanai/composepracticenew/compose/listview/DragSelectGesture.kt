package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.ui.model.DragSelection
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private class DragSelectProgress<T> {
    var anchorKey: Any? = null
    var currentFingerY = 0f
    var scrollSpeed = 0f
    var lastReportedKey: Any? = null
    var lastReportedList: List<T>? = null
    var selection: DragSelection<T>? = null
    var rangeStopped = false
}

internal sealed interface DragRange<out T> {
    data class Found<T>(val items: List<T>) : DragRange<T>

    data object AnchorGone : DragRange<Nothing>

    data object FingerUnresolved : DragRange<Nothing>
}

internal fun <T> dragRangeIn(list: List<T>, keyOf: (T) -> Any, anchorKey: Any, fingerKey: Any): DragRange<T> {
    val anchor = list.indexOfFirst { keyOf(it) == anchorKey }
    if (anchor < 0) return DragRange.AnchorGone
    val finger = list.indexOfFirst { keyOf(it) == fingerKey }
    if (finger < 0) return DragRange.FingerUnresolved
    return DragRange.Found(list.subList(minOf(anchor, finger), maxOf(anchor, finger) + 1))
}

@Composable
fun <T> Modifier.dragSelectGesture(
    listState: LazyListState,
    items: List<T>,
    keyOf: (T) -> Any,
    startSelection: (T) -> DragSelection<T>?,
    onReplaceSelection: (List<T>) -> Unit
): Modifier {
    var isDragSelecting by remember { mutableStateOf(false) }
    val progress = remember { DragSelectProgress<T>() }

    val latestItems              by rememberUpdatedState(items)
    val latestKeyOf              by rememberUpdatedState(keyOf)
    val latestStartSelection     by rememberUpdatedState(startSelection)
    val latestOnReplaceSelection by rememberUpdatedState(onReplaceSelection)

    fun stopRange() {
        progress.rangeStopped = true
        progress.scrollSpeed = 0f
        isDragSelecting = false
    }

    fun selectRangeAt(y: Float) {
        if (progress.rangeStopped) return
        val list = latestItems
        val anchorKey = progress.anchorKey ?: return
        val selection = progress.selection ?: return
        val layout = listState.layoutInfo
        val fingerKey = dragTargetKeyIn(layout.visibleItemsInfo, layout.viewportStartOffset, y) ?: return
        if (fingerKey == progress.lastReportedKey && list === progress.lastReportedList) return
        when (val range = dragRangeIn(list, latestKeyOf, anchorKey, fingerKey)) {
            is DragRange.Found -> {
                progress.lastReportedKey = fingerKey
                progress.lastReportedList = list
                latestOnReplaceSelection(selection.selectionWith(range.items, list))
            }
            DragRange.AnchorGone -> stopRange()
            DragRange.FingerUnresolved -> Unit
        }
    }

    LaunchedEffect(listState, isDragSelecting) {
        if (!isDragSelecting) {
            revealRangeEnd(listState, progress)
            return@LaunchedEffect
        }
        while (isActive) {
            if (progress.scrollSpeed != 0f && latestItems.isNotEmpty()) {
                listState.scrollBy(progress.scrollSpeed)
                selectRangeAt(progress.currentFingerY)
            }
            delay(16)
        }
    }

    return pointerInput(listState) {
        val edgePx     = 80.dp.toPx()
        val maxSpeedPx = 15.dp.toPx()

        detectOwnedDragAfterLongPress(
            tryStartDrag = { offset ->
                val list = latestItems
                val anchorKey = listState.itemKeyAtOffset(offset.y) ?: return@detectOwnedDragAfterLongPress false
                val anchorItem = list.firstOrNull { latestKeyOf(it) == anchorKey } ?: return@detectOwnedDragAfterLongPress false
                val selection = latestStartSelection(anchorItem) ?: return@detectOwnedDragAfterLongPress false
                progress.anchorKey        = anchorKey
                progress.lastReportedKey  = anchorKey
                progress.lastReportedList = list
                progress.currentFingerY   = offset.y
                progress.selection        = selection
                progress.rangeStopped     = false
                isDragSelecting = true
                latestOnReplaceSelection(selection.selectionWith(listOf(anchorItem), list))
                true
            },
            onDrag = { position ->
                if (progress.rangeStopped) return@detectOwnedDragAfterLongPress
                val y         = position.y
                val viewportH = listState.layoutInfo.viewportSize.height.toFloat()
                progress.currentFingerY = y

                progress.scrollSpeed = edgeScrollSpeed(y, viewportH, edgePx, maxSpeedPx)

                if (progress.scrollSpeed == 0f) selectRangeAt(y)
            },
            onDragEnd = { isDragSelecting = false; progress.scrollSpeed = 0f }
        )
    }
}

private suspend fun PointerInputScope.detectOwnedDragAfterLongPress(
    tryStartDrag: (Offset) -> Boolean,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
    if (!tryStartDrag(longPress.position)) return@awaitEachGesture
    try {
        var pointerId = longPress.id
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
            val change = event.changes.firstOrNull { it.id == pointerId && it.pressed }
                ?: event.changes.firstOrNull { it.pressed }
                ?: break
            pointerId = change.id
            onDrag(change.position)
        }
    } finally {
        onDragEnd()
    }
}

internal fun edgeScrollSpeed(yFromViewportTop: Float, viewportHeight: Float, edgePx: Float, maxPxPerFrame: Float): Float = when {
    yFromViewportTop < edgePx                  -> -maxPxPerFrame * edgeProximity(edgePx - yFromViewportTop, edgePx)
    yFromViewportTop > viewportHeight - edgePx ->  maxPxPerFrame * edgeProximity(yFromViewportTop - (viewportHeight - edgePx), edgePx)
    else                                       -> 0f
}

private suspend fun revealRangeEnd(listState: LazyListState, progress: DragSelectProgress<*>) {
    if (progress.rangeStopped) return
    val endKey = progress.lastReportedKey ?: return
    progress.lastReportedKey = null
    val layout = listState.layoutInfo
    val endRow = layout.visibleItemsInfo.firstOrNull { it.key == endKey } ?: return
    val hidden = hiddenBelowVisibleEnd(endRow, layout.viewportEndOffset, layout.afterContentPadding)
    if (hidden > 0) listState.animateScrollBy(hidden.toFloat())
}

internal fun hiddenBelowVisibleEnd(row: LazyListItemInfo, viewportEndOffset: Int, afterContentPadding: Int): Int =
    (row.offset + row.size - (viewportEndOffset - afterContentPadding)).coerceAtLeast(0)

private fun edgeProximity(depth: Float, edgePx: Float): Float = (depth / edgePx).coerceIn(0f, 1f)

internal fun dragTargetKeyIn(visibleItems: List<LazyListItemInfo>, viewportStartOffset: Int, yFromViewportTop: Float): Any? =
    (visibleItems.lastOrNull { it.offset - viewportStartOffset <= yFromViewportTop } ?: visibleItems.firstOrNull())?.key

private fun LazyListState.itemKeyAtOffset(y: Float): Any? {
    val start = layoutInfo.viewportStartOffset
    return layoutInfo.visibleItemsInfo
        .firstOrNull { (it.offset - start) <= y && y < (it.offset - start) + it.size }
        ?.key
}
