package com.todokanai.composepracticenew.ui.model

class DragSelection<T> private constructor(
    private val baseKeys: Set<Any>,
    private val select: Boolean,
    private val keyOf: (T) -> Any
) {
    fun selectionWith(range: List<T>, listed: List<T>): List<T> {
        val rangeKeys = range.mapTo(HashSet(), keyOf)
        val outsideRange = listed.filter { keyOf(it) in baseKeys && keyOf(it) !in rangeKeys }
        return if (select) outsideRange + range else outsideRange
    }

    companion object {
        fun <T> fresh(keyOf: (T) -> Any): DragSelection<T> = DragSelection(emptySet(), select = true, keyOf)

        fun <T> startingAt(anchor: T, selected: List<T>, keyOf: (T) -> Any): DragSelection<T> {
            val keys = selected.mapTo(HashSet(), keyOf)
            return DragSelection(keys, select = keyOf(anchor) !in keys, keyOf)
        }
    }
}
