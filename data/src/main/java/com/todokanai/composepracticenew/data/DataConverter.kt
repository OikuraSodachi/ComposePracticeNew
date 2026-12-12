package com.todokanai.composepracticenew.data

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.SortMode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataConverter @Inject constructor() {

    private fun FileEntry.toFileHolderItem(): FileHolderItem =
        FileHolderItem(
            path = path,
            isDirectory = isDirectory,
            name = name,
            sizeBytes = size,
            lastModifiedMillis = lastModifiedMillis
        )

    fun fileHolderItemList(files: List<FileEntry>, sortBy: SortMode): List<FileHolderItem> {
        return files.map { it.toFileHolderItem() }.sortedWith(sortBy.comparator)
    }

    /**
     * 찾은 순서를 지켜야 하는 검색 결과에 쓴다.
     */
    fun fileHolderItemsInOrder(files: List<FileEntry>): List<FileHolderItem> = files.map { it.toFileHolderItem() }
}
