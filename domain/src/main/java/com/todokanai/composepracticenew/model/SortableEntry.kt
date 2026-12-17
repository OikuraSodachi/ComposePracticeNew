package com.todokanai.composepracticenew.model

interface SortableEntry {
    val name: String

    val isDirectory: Boolean

    val sizeBytes: Long?

    val lastModifiedMillis: Long?
}
