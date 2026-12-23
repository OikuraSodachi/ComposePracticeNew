package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteSessionProvider

/**
 * 사용자가 정한 이름을 쓰는 작업은 실행 전에 [fileNameUseCase] 규칙을 강제한다.
 * 작업은 실행을 요청할 때(보호를 기다리기 전에) 지금 연결된 세션([RemoteSession])에 묶는다.
 * 요청할 때 연결돼 있지 않으면 저장소를 부르지 않고 [FailureReason.NotConnected] 실패로 끝낸다.
 */
class RemoteFileOperationUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val notices: OperationNoticeReporter,
    private val transferRepo: RemoteFileTransferRepository,
    private val mutationRepo: RemoteFileMutationRepository,
    private val sessions: RemoteSessionProvider,
    private val fileNameUseCase: FileNameUseCase
) {
    fun validateEntryName(name: String, location: NameLocation): Set<FileNameError> = fileNameUseCase.validate(name, location)

    /**
     * 원격 항목 [items]를 [localDestPath]에 같은 이름으로 다운로드한다. 한 번의 확인으로 고른 항목들이므로 작업 하나로 실행한다
     * (취소·"나머지에도 적용"·진행률이 모두 이 묶음 전체에 걸리도록).
     * 같은 이름의 로컬 항목은 받는 중에 그 항목을 쓰려 할 때 사용자에게 묻는다.
     */
    fun download(items: List<FileHolderItem>, localDestPath: String, onRefresh: suspend () -> Unit) {
        val session = sessions.current()
        orchestrator.launchAsking(FileOperationType.DOWNLOAD, onRefresh) { onProgress, prompts ->
            onSession(session) { transferRepo.download(it, items, localDestPath, prompts, onProgress) }
        }
    }

    /** 한 번의 확인으로 고른 항목들이므로 작업 하나로 실행한다(취소·진행률이 모두 이 묶음 전체에 걸리도록). */
    fun upload(items: List<FileHolderItem>, remoteDestPath: String, onRefresh: suspend () -> Unit) {
        val session = sessions.current()
        orchestrator.launch(FileOperationType.UPLOAD, onRefresh) { onProgress ->
            onSession(session) { transferRepo.upload(it, items, remoteDestPath, onProgress) }
        }
    }

    fun renameRemote(path: String, newName: String, onRefresh: suspend () -> Unit) {
        val entryName = notices.entryNameOrReject(newName, validateEntryName(newName, NameLocation.RenameOf(path)), NamingOperation.RENAME) ?: return
        val session = sessions.current()
        orchestrator.launchInstant(OperationKind.Instant(InstantOperation.RENAME, newName), onRefresh) {
            onSession(session) { mutationRepo.rename(it, path, entryName) }
        }
    }

    /** 확인 뒤에도 이름 변경 명령만 보내므로, 덮어쓸지와 폴더를 어떻게 다룰지는 서버 동작에 따른다. */
    fun renameOverwriteOf(isDirectory: Boolean): RenameOverwrite = RenameOverwrite.STORAGE_DEFINED

    /** [targets]의 원격 파일·디렉터리를 진행 표시·보호·취소가 있는 작업 하나로 삭제한다. 취소하면 이미 지운 항목은 그대로 둔다. */
    fun deleteRemote(targets: List<FileHolderItem>, onRefresh: suspend () -> Unit) {
        val session = sessions.current()
        orchestrator.launch(FileOperationType.REMOTE_DELETE, onRefresh) { onProgress -> onSession(session) { mutationRepo.delete(it, targets, onProgress) } }
    }

    fun makeDirectoryRemote(parentPath: String, dirName: String, onRefresh: suspend () -> Unit) {
        val entryName = notices.entryNameOrReject(dirName, validateEntryName(dirName, NameLocation.NewIn(parentPath)), NamingOperation.MAKE_FOLDER) ?: return
        val session = sessions.current()
        orchestrator.launchInstant(OperationKind.Instant(InstantOperation.MAKE_FOLDER, dirName), onRefresh) {
            onSession(session) { mutationRepo.makeDirectory(it, parentPath, entryName) }
        }
    }

    private inline fun onSession(session: RemoteSession?, run: (RemoteSession) -> IoResult<Unit>): IoResult<Unit> =
        if (session == null) IoResult.ConnectionLost(FailureReason.NotConnected) else run(session)
}
