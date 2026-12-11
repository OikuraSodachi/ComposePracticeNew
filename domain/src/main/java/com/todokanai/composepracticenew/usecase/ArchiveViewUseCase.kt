package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.ArchiveContentRepository
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider

class ArchiveViewUseCase(private val repository: ArchiveContentRepository) {

    fun canView(item: FileHolderItem): Boolean = !item.isDirectory && repository.canView(item.path)

    suspend fun contentsOf(archivePath: String, askPassword: ArchivePasswordProvider): IoResult<ArchiveContents> =
        repository.contentsOf(archivePath, askPassword)
}
