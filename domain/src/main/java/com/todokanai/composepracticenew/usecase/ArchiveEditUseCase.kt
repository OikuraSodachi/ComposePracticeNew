package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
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

/**
 * 압축 파일 안의 기존 항목을 고치는 UseCase. 압축 파일 전체를 다시 쓰므로 진행 표시가 있는 작업으로 실행한다.
 * @param orchestrator 인스턴스 ID·진행 핸들·실행 스코프를 제공하는 공통 오케스트레이터
 * @param notices 실행 전 거부 메시지를 화면에 알리도록 맡기는 OperationNoticeReporter
 * @param repository 압축 파일 안의 항목을 고치는 ArchiveEditRepository
 * @param modifiability 항목을 고칠 수 있는 압축 파일 형식을 판정하는 ArchiveModifiability
 */
class ArchiveEditUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val notices: OperationNoticeReporter,
    private val repository: ArchiveEditRepository,
    private val modifiability: ArchiveModifiability,
) {

    /**
     * [archivePath]의 압축 파일이 항목을 고칠 수 있는 형식인지 판정한다. 내용 보기가 고치기 메뉴를 보일지 정하는 데 쓴다.
     * @param archivePath 압축 파일 경로
     * @return 고칠 수 있는 형식의 이름이면 true
     */
    fun canEdit(archivePath: String): Boolean = modifiability.canModify(archivePath)

    /**
     * 압축 파일 안 항목의 새 이름을 검증한다. 앱의 공통 규칙만 판정한다 — 압축 형식의 경로 길이 한도는 이름을 바꿀 때 [ArchiveEditRepository.rename]이 판정한다.
     * @param name 사용자가 입력한 이름
     * @return 위반한 규칙의 집합. 비어 있으면 유효한 이름이다
     */
    fun validateEntryName(name: String): Set<FileNameError> = CommonNameRules.violationsOf(name)

    /**
     * 같은 이름의 같은 종류 항목 위로 [rename]을 덮어쓰기로 실행할 때 일어나는 일을 알려 준다. 파일은 기존 파일을 지우고, 폴더는 두 폴더를 합친다.
     * @param isDirectory 이름을 바꿀 항목이 폴더인지
     * @return 덮어쓰기의 결과
     */
    fun renameOverwriteOf(isDirectory: Boolean): RenameOverwrite = RenameOverwrite.replaceOrMerge(isDirectory)

    /**
     * [target] 항목의 이름을 [newName]으로 바꾼다. 이름이 규칙을 위반하면 실행하지 않고 그 거부를 알린다.
     * @param target 이름을 바꿀 항목
     * @param newName 새 이름
     * @param overwrite 사용자가 덮어쓰기를 확인했으면 true
     * @param onRefresh 작업 완료 후 목록을 갱신하는 suspend 콜백
     * @return Unit
     */
    fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onRefresh: suspend () -> Unit) {
        if (notices.rejectsInvalidName(validateEntryName(newName), newName, NamingOperation.RENAME)) return
        orchestrator.launch(FileOperationType.ARCHIVE_RENAME, onRefresh) { onProgress ->
            repository.rename(target, newName, overwrite, onProgress)
        }
    }

    /**
     * [selection]으로 고른 항목을 지운다.
     * @param selection 지울 항목. 키가 하나 이상이어야 한다
     * @param onRefresh 작업 완료 후 목록을 갱신하는 suspend 콜백
     * @return Unit
     */
    fun delete(selection: ArchiveEntrySelection, onRefresh: suspend () -> Unit) {
        orchestrator.launch(FileOperationType.ARCHIVE_DELETE, onRefresh) { onProgress ->
            repository.delete(selection, onProgress)
        }
    }

    /**
     * [selection]으로 고른 항목을 같은 압축 파일 안의 [destination] 폴더로 옮긴다. 목적지가 고른 항목이 있는 폴더이거나 고른 폴더 자신·그 안쪽이면 실행하지 않고 거부를 알린다.
     * 같은 이름의 항목은 옮기는 중에 묻는다([ArchiveEditRepository.move]).
     * @param selection 옮길 항목. 키가 하나 이상이어야 하고, 압축 해제 위치 밖을 가리키는 경로 항목이 없어야 한다
     * @param destination 옮겨 갈 폴더의 이름들(루트부터, 비었으면 루트)
     * @param onRefresh 작업 완료 후 목록을 갱신하는 suspend 콜백
     * @return Unit
     */
    fun move(selection: ArchiveEntrySelection, destination: List<String>, onRefresh: suspend () -> Unit) {
        if (rejectsDestination(selection, destination)) return
        orchestrator.launchAsking(FileOperationType.ARCHIVE_MOVE, onRefresh) { onProgress, prompts ->
            repository.move(selection, destination, prompts, onProgress)
        }
    }

    /**
     * [destination]이 [selection]과 맞지 않는 목적지면 거부 메시지를 보관하고 작업을 중단해야 함을 알린다.
     * 로컬 이동([LocalFileOperationUseCase])과 같이 두 가지를 사유마다 다른 메시지로 알린다: 고른 폴더 자신이거나 그 안쪽(자기 안으로), 고른 항목이 있는 폴더(제자리).
     * 경로를 합성하지 않도록 폴더 이름 목록으로 판정한다.
     * @param selection 옮길 항목
     * @param destination 옮겨 갈 폴더의 이름들(루트부터)
     * @return 맞지 않는 목적지라 작업을 실행하지 않아야 하면 true
     */
    private fun rejectsDestination(selection: ArchiveEntrySelection, destination: List<String>): Boolean {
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

    /**
     * [path] 폴더가 [folder] 자신이거나 그 안쪽인지 판별한다.
     * @param path 판별할 폴더의 이름들(루트부터)
     * @param folder 기준 폴더의 이름들(루트부터)
     * @return 자신이거나 안쪽이면 true
     */
    private fun isInside(path: List<String>, folder: List<String>): Boolean = path.size >= folder.size && path.subList(0, folder.size) == folder
}
