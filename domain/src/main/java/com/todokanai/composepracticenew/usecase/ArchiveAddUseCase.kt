package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveModifiability

class ArchiveAddUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val repository: ArchiveAddRepository,
    private val modifiability: ArchiveModifiability,
) {

    fun canAddTo(archivePath: String): Boolean = modifiability.canModify(archivePath)

    fun add(sources: Set<String>, archivePath: String, folderNames: List<String>, onRefresh: suspend () -> Unit) {
        // 빈 선택은 선택 상태가 꺼내 주지 않는다 — 여기 닿았다면 구현 오류다
        require(sources.isNotEmpty()) { "넣을 항목 없이 압축 파일에 추가할 수 없습니다" }
        orchestrator.launchAsking(FileOperationType.ARCHIVE_ADD, onRefresh) { onProgress, prompts ->
            repository.addFiles(sources, archivePath, folderNames, resolveConflict = prompts, askPassword = prompts, onProgress = onProgress)
        }
    }
}
