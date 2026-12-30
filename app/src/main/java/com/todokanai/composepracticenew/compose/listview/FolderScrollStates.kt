package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntSize

internal class FolderRows<F, T>(
    private val items: List<T>,
    private val listKeyOf: (T) -> Any,
    private val folderListKeyOf: (F) -> Any,
    private val identityOf: (T) -> String
) {
    fun identityAt(listKey: Any): String? = items.firstOrNull { listKeyOf(it) == listKey }?.let(identityOf)

    fun identityAtIndex(index: Int): String? = items.getOrNull(index)?.let(identityOf)

    fun indexOfIdentity(identity: String): Int? = indexOrNull { identityOf(it) == identity }

    fun isRowOf(folder: F, listKey: Any): Boolean = folderListKeyOf(folder) == listKey

    fun indexOfFolder(folder: F): Int? = indexOrNull { isRowOf(folder, listKeyOf(it)) }

    private fun indexOrNull(matches: (T) -> Boolean): Int? = items.indexOfFirst(matches).takeIf { it >= 0 }
}

internal class FolderTransition(val state: LazyListState, val commit: () -> Unit)

internal class FolderScrollStates<F : Any> private constructor(
    private var restored: LeftFolder<F>?,
    private var enteredRows: Map<F, EnteredRow<F>>
) {
    constructor() : this(restored = null, enteredRows = emptyMap())

    private var shown: ShownFolder<F>? = null

    fun shownState(): LazyListState? = shown?.state

    fun transitionTo(folder: F, rows: FolderRows<F, *>, screenHeight: Int, parentOf: (F) -> F?): FolderTransition {
        val current = shown
        if (current?.folder == folder) return FolderTransition(current.state, commit = {})

        val left = current?.folder ?: restored?.folder
        val state = when {
            left == null -> LazyListState()
            left == folder -> stateAtTopRow(restored?.topRow, rows)
            else -> childToward(left, folder, parentOf)?.let { stateAtEnteredFolder(folder, it, rows, screenHeight) } ?: LazyListState()
        }
        val ancestors = generateSequence(parentOf(folder), parentOf).toSet()
        val keptRows = (enteredRows + enteredRowOf(current, folder, parentOf)).filterKeys { it in ancestors }
        val next = ShownFolder(folder, state, startRowOf(state, rows), rows, screenHeight)
        return FolderTransition(state) {
            enteredRows = keptRows
            restored = null
            shown = next
        }
    }

    fun updateShown(rows: FolderRows<F, *>, screenHeight: Int) {
        shown?.rows = rows
        shown?.screenHeight = screenHeight
    }

    private fun childToward(descendant: F, ancestor: F, parentOf: (F) -> F?): F? =
        generateSequence(descendant, parentOf).firstOrNull { parentOf(it) == ancestor }

    private fun enteredRowOf(left: ShownFolder<F>?, target: F, parentOf: (F) -> F?): Map<F, EnteredRow<F>> {
        val entered = left?.let { childToward(target, it.folder, parentOf) } ?: return emptyMap()
        val row = left.visibleRow { left.rows.isRowOf(entered, it.key) } ?: return emptyMap()
        return mapOf(left.folder to EnteredRow(entered, row.offset, left.screenHeight))
    }

    private fun stateAtEnteredFolder(folder: F, entered: F, rows: FolderRows<F, *>, screenHeight: Int): LazyListState? {
        val index = rows.indexOfFolder(entered) ?: return null
        val top = enteredRows[folder]?.takeIf { it.folder == entered && it.screenHeight == screenHeight }?.top ?: 0
        return LazyListState(index, -top)
    }

    private fun stateAtTopRow(topRow: TopRow?, rows: FolderRows<F, *>): LazyListState {
        val index = topRow?.let { rows.indexOfIdentity(it.identity) } ?: return LazyListState()
        return LazyListState(index, topRow.scrolledPast)
    }

    private fun startRowOf(state: LazyListState, rows: FolderRows<F, *>): TopRow? = Snapshot.withoutReadObservation {
        rows.identityAtIndex(state.firstVisibleItemIndex)?.let { TopRow(it, state.firstVisibleItemScrollOffset.coerceAtLeast(0)) }
    }

    private fun leftFolder(): LeftFolder<F>? {
        val current = shown ?: return restored
        if (!current.isDrawn()) return LeftFolder(current.folder, current.startRow)
        val topIndex = Snapshot.withoutReadObservation { current.state.firstVisibleItemIndex }
        val topRow = current.visibleRow { it.index == topIndex }?.let { row ->
            current.rows.identityAt(row.key)?.let { TopRow(it, -row.offset) }
        }
        return LeftFolder(current.folder, topRow)
    }

    private class ShownFolder<F>(
        val folder: F,
        val state: LazyListState,
        val startRow: TopRow?,
        var rows: FolderRows<F, *>,
        var screenHeight: Int
    ) {
        fun isDrawn(): Boolean = Snapshot.withoutReadObservation { state.layoutInfo.viewportSize != IntSize.Zero }

        fun visibleRow(matches: (LazyListItemInfo) -> Boolean): LazyListItemInfo? =
            Snapshot.withoutReadObservation { state.layoutInfo.visibleItemsInfo.firstOrNull(matches) }
    }

    private class LeftFolder<F>(val folder: F, val topRow: TopRow?)

    private class TopRow(val identity: String, val scrolledPast: Int)

    private class EnteredRow<F>(val folder: F, val top: Int, val screenHeight: Int)

    companion object {
        private const val ENTERED_ROW_FIELDS = 4

        fun <F : Any> saver(): Saver<FolderScrollStates<F>, Any> = listSaver(
            save = { states -> listOf(savedLeftFolder(states.leftFolder()), savedEnteredRows(states.enteredRows)) },
            restore = { (left, entered) -> FolderScrollStates(restoredLeftFolder(left), restoredEnteredRows(entered)) }
        )

        private fun <F : Any> savedLeftFolder(left: LeftFolder<F>?): ArrayList<Any> = arrayListOf<Any>().apply {
            left?.let { add(it.folder) }
            left?.topRow?.let { addAll(listOf(it.identity, it.scrolledPast)) }
        }

        private fun <F : Any> savedEnteredRows(rows: Map<F, EnteredRow<F>>): ArrayList<Any> =
            rows.flatMapTo(arrayListOf()) { (parent, row) -> listOf(parent, row.folder, row.top, row.screenHeight) }

        @Suppress("UNCHECKED_CAST")
        private fun <F : Any> restoredLeftFolder(saved: List<Any>): LeftFolder<F>? {
            val folder = saved.firstOrNull() ?: return null
            val topRow = if (saved.size > 1) TopRow(saved[1] as String, saved[2] as Int) else null
            return LeftFolder(folder as F, topRow)
        }

        @Suppress("UNCHECKED_CAST")
        private fun <F : Any> restoredEnteredRows(saved: List<Any>): Map<F, EnteredRow<F>> =
            saved.chunked(ENTERED_ROW_FIELDS).associate { (parent, folder, top, screenHeight) ->
                parent as F to EnteredRow(folder as F, top as Int, screenHeight as Int)
            }
    }
}

@Composable
internal fun <F : Any> rememberFolderScrollState(
    shownFolder: F?,
    rows: FolderRows<F, *>,
    parentOf: (F) -> F?,
    screenHeight: Int = LocalConfiguration.current.screenHeightDp
): LazyListState {
    val states = rememberSaveable(saver = FolderScrollStates.saver<F>()) { FolderScrollStates() }
    if (shownFolder == null) return remember(states) { states.shownState() ?: LazyListState() }
    val transition = remember(states, shownFolder) { states.transitionTo(shownFolder, rows, screenHeight, parentOf) }
    SideEffect {
        transition.commit()
        states.updateShown(rows, screenHeight)
    }
    return transition.state
}
