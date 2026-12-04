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
 * @param editUseCase 새 이름의 규칙과 덮어쓰기의 결과를 정하는 ArchiveEditUseCase
 * @param conflictCheckUseCase 같은 폴더의 기존 항목과 겹치는 방식을 판정하는 ConflictCheckUseCase
 */
class ArchiveEntryNamingStateHolder(
    private val editUseCase: ArchiveEditUseCase,
    private val conflictCheckUseCase: ConflictCheckUseCase,
) {

    /** 이름 변경의 "충돌 판정 → 즉시 실행 / 덮어쓰기 확인 대기" 흐름을 관리한다. */
    private val renameGate = RenameConfirmGate()

    /** 같은 이름의 항목이 있어 확인을 기다리는 이름 변경. */
    val pendingRename: StateFlow<PendingRename?> = renameGate.pending

    /**
     * [folder]의 [key] 항목을 [name]으로 바꿀 때의 위반 규칙 집합을 반환한다. 이름 규칙에 더해, 같은 폴더에 종류가 다른 같은 이름 항목이 있으면
     * [FileNameError.EXISTS_AS_OTHER_TYPE]을 포함한다. 같은 종류의 겹침은 오류가 아니라 확인 대상이다.
     * @param folder 이름을 바꿀 항목이 있는 폴더
     * @param key 이름을 바꿀 항목의 키
     * @param name 사용자가 입력한 새 이름
     * @return 위반한 규칙의 집합. 비어 있으면 확인 버튼을 누를 수 있다
     */
    fun validate(folder: ArchiveFolder, key: ArchiveEntryKey, name: String): Set<FileNameError> {
        val errors = editUseCase.validateEntryName(name)
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, key, name)
        return if (conflict == RenameConflict.TYPE_MISMATCH) errors + FileNameError.EXISTS_AS_OTHER_TYPE else errors
    }

    /**
     * [folder]의 [key] 항목을 [name]으로 바꾸는 요청을 판정한다. 같은 이름의 파일·폴더가 있으면 실행하지 않고 [pendingRename]으로 확인을 요청하고,
     * 아니면 [execute]를 덮어쓰기 없음(false)으로 즉시 부른다.
     * @param folder 이름을 바꿀 항목이 있는 폴더
     * @param key 이름을 바꿀 항목의 키
     * @param isDirectory 이름을 바꿀 항목이 폴더인지
     * @param name 새 이름
     * @param execute 덮어쓰기 여부를 받아 이름 변경을 실행하는 함수
     */
    fun request(folder: ArchiveFolder, key: ArchiveEntryKey, isDirectory: Boolean, name: String, execute: (overwrite: Boolean) -> Unit) {
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, key, name)
        renameGate.request(name, conflict, editUseCase.renameOverwriteOf(isDirectory), execute)
    }

    /** 확인을 기다리는 이름 변경을 [request]에 넘긴 실행 함수에 덮어쓰기(true)로 넘겨 실행한다. */
    fun confirm() = renameGate.confirm()

    /** 확인을 기다리는 이름 변경을 취소한다. */
    fun cancel() = renameGate.cancel()
}
