package com.todokanai.composepracticenew.model

/** 선언 순서가 표시 순서다. */
enum class SortMode(val comparator: Comparator<SortableEntry>) {
    BY_DEFAULT(compareBy<SortableEntry> { !it.isDirectory }.thenBy { it.name }),
    BY_NAME_ASCENDING(compareBy { it.name }),
    BY_NAME_DESCENDING(compareByDescending { it.name }),
    BY_SIZE_ASCENDING(compareBy(nullsFirst(naturalOrder())) { it.sizeBytes }),
    BY_SIZE_DESCENDING(compareBy(nullsLast(reverseOrder())) { it.sizeBytes }),
    BY_TYPE_ASCENDING(compareBy { it.extension() }),
    BY_TYPE_DESCENDING(compareByDescending { it.extension() }),
    BY_DATE_ASCENDING(compareBy { it.lastModifiedMillis }),
    BY_DATE_DESCENDING(compareByDescending { it.lastModifiedMillis })
}

private fun SortableEntry.extension(): String = FileNameParts.extensionOf(name) ?: ""
