package com.todokanai.composepracticenew.model

/** [SortMode]가 정렬에 쓰는 항목 속성. 파일 목록 항목과 압축 파일 안의 항목이 같은 정렬 규칙을 쓰도록 둘이 함께 구현한다. */
interface SortableEntry {
    val name: String

    val isDirectory: Boolean

    val sizeBytes: Long?

    val lastModifiedMillis: Long?
}
