package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.StoragePathRules

/**
 * 사용자가 정한 이름을 쓰는 작업은 실행 전에 [fileNameUseCase] 규칙을 강제한다.
 * @param paths 출발지와 목적지의 위치 관계를 판별할 로컬 저장소의 경로 규칙
 */
class LocalFileOperationUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val notices: OperationNoticeReporter,
    private val fileActionRepo: FileActionRepository,
    private val fileNameUseCase: FileNameUseCase,
    private val paths: StoragePathRules
) {
    fun validateEntryName(name: String, location: NameLocation): Set<FileNameError> = fileNameUseCase.validate(name, location)

    /**
     * 저장소의 제약(길이 한도 등)은 [format]의 확장자를 포함해 판정한다.
     * @param name 사용자가 입력한 압축 파일 이름(확장자 제외)
     */
    fun validateArchiveName(name: String, folderPath: String, format: ArchiveFormat): Set<FileNameError> =
        fileNameUseCase.validate(name, NameLocation.NewIn(folderPath), format.extension)

    private fun rejectsDestination(files: Set<String>, destPath: String, operation: RelocateOperation): Boolean {
        files.firstOrNull { isIntoItself(it, destPath) }?.let { srcPath ->
            notices.report(NoticeMessage.DestinationInsideSource(operation, paths.displayNameOf(srcPath)))
            return true
        }
        if (files.any { isInPlace(it, destPath) }) {
            notices.report(NoticeMessage.SameDestination(operation))
            return true
        }
        return false
    }

    private fun isInPlace(srcPath: String, destPath: String): Boolean = paths.getParentPath(srcPath) == destPath

    private fun isIntoItself(srcPath: String, destPath: String): Boolean =
        generateSequence(destPath) { paths.getParentPath(it) }.any { it == srcPath }

    /**
     * 목적지가 원본의 부모이거나 원본 자신·그 안쪽이면 실행하지 않고 거부를 알린다.
     * 같은 이름의 항목은 복사하는 중에 그 항목을 쓰려 할 때 사용자에게 묻는다.
     */
    fun copy(files: Set<String>, destPath: String, onRefresh: suspend () -> Unit) {
        if (rejectsDestination(files, destPath, RelocateOperation.COPY)) return
        orchestrator.launchAsking(FileOperationType.COPY, onRefresh) { onProgress, prompts ->
            fileActionRepo.copyAction(files, destPath, prompts, onProgress)
        }
    }

    fun delete(files: Set<String>, onRefresh: suspend () -> Unit) {
        orchestrator.launch(FileOperationType.DELETE, onRefresh) { onProgress ->
            fileActionRepo.deleteFiles(files, onProgress)
        }
    }

    /**
     * 목적지가 원본의 부모이거나 원본 자신·그 안쪽이면 실행하지 않고 거부를 알린다.
     * 같은 이름의 항목은 이동하는 중에 그 항목을 쓰려 할 때 사용자에게 묻는다.
     */
    fun move(files: Set<String>, destPath: String, onRefresh: suspend () -> Unit) {
        if (rejectsDestination(files, destPath, RelocateOperation.MOVE)) return
        orchestrator.launchAsking(FileOperationType.MOVE, onRefresh) { onProgress, prompts ->
            fileActionRepo.moveFile(files, destPath, prompts, onProgress)
        }
    }

    /**
     * [files]를 [parentPath] 아래 [name]에 [format]의 확장자를 붙인 아카이브로 압축한다. 저장소가 [format]을 지원하지 않거나 이름이 규칙을 위반하면 실행하지 않고 그 거부를 알린다.
     * 같은 이름이 있을 때의 처리는 [FileActionRepository.compressAction]에 있다.
     * @param name 생성할 아카이브 이름(확장자 제외)
     * @param password 아카이브를 암호화할 비밀번호. null이면 암호화하지 않는다
     */
    fun compress(files: Set<String>, parentPath: String, name: String, format: ArchiveFormat, password: ArchivePassword?, onRefresh: suspend () -> Unit) {
        if (rejectsUnsupportedFormat(format)) return
        val baseName = notices.entryNameOrReject(name, validateArchiveName(name, parentPath, format), NamingOperation.COMPRESS, displayName = "$name${format.extension}") ?: return
        orchestrator.launch(FileOperationType.COMPRESS, onRefresh) { onProgress ->
            fileActionRepo.compressAction(files, parentPath, baseName, format, password, onProgress)
        }
    }

    /** 같은 이름의 항목과 암호화된 항목의 비밀번호는 실행 중에 묻는다([FileActionRepository.unzipAction]). */
    fun unzip(target: UnzipTarget, destPath: String, layout: ExtractLayout, onRefresh: suspend () -> Unit) {
        orchestrator.launchAsking(FileOperationType.UNZIP, onRefresh) { onProgress, prompts ->
            fileActionRepo.unzipAction(target, destPath, layout, resolveConflict = prompts, askPassword = prompts, onProgress = onProgress)
        }
    }

    /**
     * [items]를 [unzip]으로 풀 대상 하나로 묶는다. 형식과 분할 볼륨의 묶음은 [FileActionRepository.extractionTargetOf]로만 정한다.
     * @return 폴더가 있거나 아카이브 하나로 묶이지 않으면 null
     */
    fun unzipTargetOf(items: List<FileHolderItem>): UnzipTarget? =
        if (items.any { it.isDirectory }) null else fileActionRepo.extractionTargetOf(items.mapTo(HashSet()) { it.path })?.let(::UnzipTarget)

    /** [unzipTargetOf]와 같이 묶되, 묶이지 않으면 압축 해제 실패를 알린다. */
    fun unzipTargetOrReject(items: List<FileHolderItem>): UnzipTarget? =
        unzipTargetOf(items) ?: null.also {
            notices.report(NoticeMessage.OperationFailed(OperationKind.Tracked(FileOperationType.UNZIP), IoResult.ItemFailed(FailureReason.Unexpected)))
        }

    fun rename(path: String, newName: String, onNameTaken: OnNameTaken, onRefresh: suspend () -> Unit) {
        val entryName = notices.entryNameOrReject(newName, validateEntryName(newName, NameLocation.RenameOf(path)), NamingOperation.RENAME) ?: return
        orchestrator.launchInstant(OperationKind.Instant(InstantOperation.RENAME, newName), onRefresh) {
            fileActionRepo.renameFile(path, entryName, onNameTaken)
        }
    }

    fun renameOverwriteOf(isDirectory: Boolean): RenameOverwrite = RenameOverwrite.replaceOrMerge(isDirectory)

    fun makeDirectory(parentPath: String, name: String, onRefresh: suspend () -> Unit) {
        val entryName = notices.entryNameOrReject(name, validateEntryName(name, NameLocation.NewIn(parentPath)), NamingOperation.MAKE_FOLDER) ?: return
        orchestrator.launchInstant(OperationKind.Instant(InstantOperation.MAKE_FOLDER, name), onRefresh) {
            fileActionRepo.makeDirectory(parentPath, entryName)
        }
    }

    private fun rejectsUnsupportedFormat(format: ArchiveFormat): Boolean {
        if (format in fileActionRepo.supportedArchiveFormats()) return false
        notices.report(NoticeMessage.UnsupportedArchiveFormat(format.extension))
        return true
    }
}
