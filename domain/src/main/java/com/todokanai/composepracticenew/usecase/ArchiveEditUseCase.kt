package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.CommonNameRules
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchiveEditRepository
import com.todokanai.composepracticenew.repository.ArchiveModifiability
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

class ArchiveEditUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val notices: OperationNoticeReporter,
    private val repository: ArchiveEditRepository,
    private val modifiability: ArchiveModifiability,
) {

    fun canEdit(archivePath: String): Boolean = modifiability.canModify(archivePath)

    /** 앱의 공통 규칙만 판정한다 — 압축 형식의 경로 길이 한도는 이름을 바꿀 때 [ArchiveEditRepository.rename]이 판정한다. */
    fun validateEntryName(name: String): Set<FileNameError> = CommonNameRules.violationsOf(name)

    fun renameOverwriteOf(isDirectory: Boolean): RenameOverwrite = RenameOverwrite.replaceOrMerge(isDirectory)

    fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onRefresh: suspend () -> Unit) {
        val entryName = notices.entryNameOrReject(newName, validateEntryName(newName), NamingOperation.RENAME) ?: return
        orchestrator.launch(FileOperationType.ARCHIVE_RENAME, onRefresh) { onProgress ->
            repository.rename(target, entryName, overwrite, onProgress)
        }
    }

    fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>, onRefresh: suspend () -> Unit) {
        orchestrator.launch(FileOperationType.ARCHIVE_DELETE, onRefresh) { onProgress ->
            repository.delete(selection, onProgress)
        }
    }

    /**
     * 목적지가 고른 항목이 있는 폴더이거나 고른 폴더 자신·그 안쪽이면 실행하지 않고 거부를 알린다.
     * 같은 이름의 항목은 옮기는 중에 묻는다([ArchiveEditRepository.move]).
     * @param destination 옮겨 갈 폴더의 이름들(루트부터, 비었으면 루트)
     */
    fun move(selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>, destination: List<String>, onRefresh: suspend () -> Unit) {
        if (rejectsDestination(selection, destination)) return
        orchestrator.launchAsking(FileOperationType.ARCHIVE_MOVE, onRefresh) { onProgress, prompts ->
            repository.move(selection, destination, prompts, onProgress)
        }
    }

    private fun rejectsDestination(selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>, destination: List<String>): Boolean {
        selection.keys.filterIsInstance<ArchiveEntryKey.Folder>().firstOrNull { isInside(destination, selection.folderNames + it.name) }?.let { folder ->
            notices.report(NoticeMessage.DestinationInsideSource(RelocateOperation.MOVE, folder.name))
            return true
        }
        if (destination == selection.folderNames) {
            notices.report(NoticeMessage.SameDestination(RelocateOperation.MOVE))
            return true
        }
        return false
    }

    private fun isInside(path: List<String>, folder: List<String>): Boolean = path.size >= folder.size && path.subList(0, folder.size) == folder
}
