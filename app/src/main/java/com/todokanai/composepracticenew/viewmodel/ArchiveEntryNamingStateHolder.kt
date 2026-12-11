package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import kotlinx.coroutines.flow.StateFlow

/**
 * 압축 파일 내용 보기의 이름 변경 흐름(새 이름 검증 → 같은 이름 판정 → 겹치지 않으면 실행 / 같은 종류가 겹치면 덮어쓰기 확인 후 실행)을 맡는다.
 * 판정은 내용 보기가 읽은 폴더로 한다([ConflictCheckUseCase.findArchiveRenameConflict]). [ArchiveEditStateHolder]가 구성으로 보유한다.
 */
class ArchiveEntryNamingStateHolder(
    private val editUseCase: ArchiveEditUseCase,
    private val conflictCheckUseCase: ConflictCheckUseCase,
) {

    private val renameGate = RenameConfirmGate()

    val pendingRename: StateFlow<PendingRename?> = renameGate.pending

    /**
     * [folder]의 [key] 항목을 [name]으로 바꿀 때의 위반 규칙 집합을 반환한다. 이름 규칙에 더해, 같은 폴더에 종류가 다른 같은 이름 항목이 있으면
     * [FileNameError.EXISTS_AS_OTHER_TYPE]을 포함한다. 같은 종류의 겹침은 오류가 아니라 확인 대상이다.
     * @return 위반한 규칙의 집합. 비어 있으면 확인 버튼을 누를 수 있다
     */
    fun validate(folder: ArchiveFolder, key: ArchiveEntryKey, name: String): Set<FileNameError> {
        val errors = editUseCase.validateEntryName(name)
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, key, name)
        return if (conflict == RenameConflict.TYPE_MISMATCH) errors + FileNameError.EXISTS_AS_OTHER_TYPE else errors
    }

    fun request(folder: ArchiveFolder, key: ArchiveEntryKey, isDirectory: Boolean, name: String, execute: (overwrite: Boolean) -> Unit) {
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, key, name)
        renameGate.request(name, conflict, editUseCase.renameOverwriteOf(isDirectory), execute)
    }

    fun confirm() = renameGate.confirm()

    fun cancel() = renameGate.cancel()
}
