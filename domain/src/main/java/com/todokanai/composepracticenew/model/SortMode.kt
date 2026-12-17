package com.todokanai.composepracticenew.model

/**
 * 선언 순서가 표시 순서다.
 * @param id DataStore에 저장되는 문자열 식별자. 기존 저장값과 호환되도록 바꾸지 않는다. 저장 전용이며 UI 표시·선택 판별에 쓰지 않는다
 */
enum class SortMode(val id: String, val comparator: Comparator<SortableEntry>) {
    BY_DEFAULT("BY_DEFAULT", compareBy<SortableEntry> { !it.isDirectory }.thenBy { it.name }),
    BY_NAME_ASCENDING("BY_NAME_ASCENDING", compareBy { it.name }),
    BY_NAME_DESCENDING("BY_NAME_DESCENDING", compareByDescending { it.name }),
    BY_SIZE_ASCENDING("BY_SIZE_ASCENDING", compareBy(nullsFirst(naturalOrder())) { it.sizeBytes }),
    BY_SIZE_DESCENDING("BY_SIZE_DESCENDING", compareBy(nullsLast(reverseOrder())) { it.sizeBytes }),
    BY_TYPE_ASCENDING("BY_TYPE_ASCENDING", compareBy { it.extension() }),
    BY_TYPE_DESCENDING("BY_TYPE_DESCENDING", compareByDescending { it.extension() }),
    BY_DATE_ASCENDING("BY_DATE_ASCENDING", compareBy { it.lastModifiedMillis }),
    BY_DATE_DESCENDING("BY_DATE_DESCENDING", compareByDescending { it.lastModifiedMillis });

    companion object {
        fun fromId(id: String?): SortMode = entries.firstOrNull { it.id == id } ?: BY_DEFAULT
    }
}

private fun SortableEntry.extension(): String = FileNameParts.extensionOf(name) ?: ""
