package com.todokanai.composepracticenew.model

/**
 * @param sizeBytes 디렉터리(자기 크기가 없음)와, 저장소가 크기를 알려주지 않은 파일은 null
 * @param lastModifiedMillis epoch 밀리초
 */
data class FileHolderItem(
    val path: String,
    override val isDirectory: Boolean,
    override val name: String,
    override val sizeBytes: Long?,
    override val lastModifiedMillis: Long
) : SortableEntry
