package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.flow.StateFlow

/**
 * 목록 화면의 이름 변경(검증·충돌 판정·덮어쓰기 확인 대기)과 새 폴더 이름(대상 폴더·이름 제안·검증)을 맡는다. 로컬·원격 목록 ViewModel이 보유하고 화면이 멤버를 직접 쓴다.
 * 이름 변경 실행은 저장소마다 다르므로 ViewModel이 [requestRename]에 넘기고,
 * 새 폴더 생성은 ViewModel이 실행한다.
 * @param validateEntryName 이름과 그 이름이 놓일 경로를 받아 화면이 다루는 저장소의 이름 규칙 위반 집합을 반환하는 함수
 * @param renameOverwriteOf 이름을 바꿀 항목이 폴더인지를 받아, 같은 종류 항목 위로 덮어쓰면 화면이 다루는 저장소에서 일어나는 일을 반환하는 함수
 * @param folder 판정할 목록을 가진 화면의 탐색 UseCase
 * @param folderNames 새 폴더 다이얼로그의 기본 이름 제공자
 */
class EntryNamingStateHolder(
    private val validateEntryName: (name: String, location: String) -> Set<FileNameError>,
    private val renameOverwriteOf: (isDirectory: Boolean) -> RenameOverwrite,
    private val conflictCheckUseCase: ConflictCheckUseCase,
    private val folder: FileNavigatorUseCase,
    private val folderNames: NewFolderNameDefaults,
) {

    private val renameGate = RenameConfirmGate()

    val pendingRename: StateFlow<PendingRename?> = renameGate.pending

    fun validateRename(item: FileHolderItem, name: String): Set<FileNameError> {
        val errors = validateEntryName(name, item.path)
        val conflict = conflictCheckUseCase.previewRenameConflict(
            targetPath = item.path,
            targetIsDirectory = item.isDirectory,
            newName = name,
            folder = folder,
        )
        return if (conflict == RenameConflict.TYPE_MISMATCH) errors + FileNameError.EXISTS_AS_OTHER_TYPE else errors
    }

    fun requestRename(item: FileHolderItem, name: String, execute: (overwrite: Boolean) -> Unit) {
        val conflict = renameConflictOf(item, name) ?: return
        renameGate.request(name, conflict, renameOverwriteOf(item.isDirectory), execute)
    }

    fun confirmRename() = renameGate.confirm()

    fun cancelRename() = renameGate.cancel()

    val newFolderTarget: StateFlow<String?> = folder.currentPath

    fun suggestNewFolderName(): String = conflictCheckUseCase.suggestNewEntryName(
        baseName = folderNames.defaultNewFolderName,
        extension = "",
        folder = folder,
    )

    /**
     * [target] 폴더에 만들 새 폴더 이름 [name]을 검증한다. 실행 시점의 강제는 UseCase가 한다.
     * @param target 다이얼로그를 연 때 정한 대상 폴더 — 새 폴더를 만드는 ViewModel 함수에도 같은 값이 넘어간다
     * @return 위반한 규칙의 집합. 비어 있으면 유효하다
     */
    fun validateNewFolderName(target: String, name: String): Set<FileNameError> = validateEntryName(name, target)

    private fun renameConflictOf(item: FileHolderItem, name: String): RenameConflict? =
        conflictCheckUseCase.findRenameConflict(
            targetPath = item.path,
            targetIsDirectory = item.isDirectory,
            newName = name,
            folder = folder,
        )
}
