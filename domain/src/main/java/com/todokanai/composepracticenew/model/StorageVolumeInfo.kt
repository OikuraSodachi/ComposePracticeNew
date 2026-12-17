package com.todokanai.composepracticenew.model

/**
 * @param totalSpace 전체 용량(bytes)
 * @param freeSpace 사용 가능한 용량(bytes)
 */
data class StorageVolumeInfo(
    val path: String,
    val totalSpace: Long,
    val freeSpace: Long
)
