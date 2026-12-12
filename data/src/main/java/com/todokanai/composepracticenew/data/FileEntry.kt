package com.todokanai.composepracticenew.data

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long?,
    val lastModifiedMillis: Long,
)
