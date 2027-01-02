package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.NonEmptySet
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveModifiability

class ArchiveAddUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val repository: ArchiveAddRepository,
    private val modifiability: ArchiveModifiability,
) {

    fun canAddTo(archivePath: String): Boolean = modifiability.canModify(archivePath)

    fun add(sources: NonEmptySet<String>, archivePath: String, folderPath: ArchiveFolderPath, onRefresh: suspend () -> Unit) {
        orchestrator.launchAsking(FileOperationType.ARCHIVE_ADD, onRefresh) { onProgress, prompts ->
            repository.addFiles(sources, archivePath, folderPath, resolveConflict = prompts, askPassword = prompts, onProgress = onProgress)
        }
    }
}
