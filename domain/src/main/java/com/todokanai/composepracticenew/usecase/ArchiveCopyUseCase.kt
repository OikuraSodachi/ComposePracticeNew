package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepository

class ArchiveCopyUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val repository: ArchiveEntryCopyRepository,
) {

    /** 같은 이름의 항목과 암호화된 항목의 비밀번호는 실행 중에 묻는다([ArchiveEntryCopyRepository.extractEntries]). */
    fun copy(selection: ArchiveEntrySelection<ArchiveEntryKey>, destPath: String, onRefresh: suspend () -> Unit) {
        orchestrator.launchAsking(FileOperationType.ARCHIVE_COPY, onRefresh) { onProgress, prompts ->
            repository.extractEntries(selection, destPath, resolveConflict = prompts, askPassword = prompts, onProgress = onProgress)
        }
    }
}
