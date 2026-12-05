package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.flow.StateFlow

/**
 * 압축 파일 내용 보기에서 압축 파일을 바꾸는 작업(지금 폴더에 로컬 항목 추가, 항목 이름 변경·삭제·이동)의 가능 판정·대상 꺼내기·실행·끝난 뒤 다시 읽기를 맡는다.
 * ViewModel이 구성으로 보유하고 화면이 멤버를 직접 쓴다. 넣거나 고칠 수 없는 압축 파일이면 대상을 꺼내지 않는다 — 바꿀 수 없는데 선택만 비우지 않도록.
 * @param archivePath 보고 있는 압축 파일의 경로
 * @param archiveAddUseCase 압축 파일에 로컬 항목을 넣는 UseCase
 * @param archiveEditUseCase 압축 파일을 바꿀 수 있는지 판정하고 안의 항목을 고치는 UseCase
 * @param conflictCheckUseCase 이름 변경의 같은 이름 판정을 하는 UseCase
 * @param localNavigator 작업이 끝난 뒤 로컬 목록(바뀐 압축 파일 크기)을 다시 조회하는 탐색 UseCase
 * @param loadedContents 다 읽은 목록을 돌려주는 함수. 다 읽지 않았으면 null
 * @param folderNames 지금 폴더(루트부터의 이름들)를 돌려주는 함수
 * @param loadedFolder 다 읽은 목록에서 폴더 이름들(루트부터)이 가리키는 폴더를 돌려주는 함수. 목록을 다 읽지 않았거나 폴더가 없으면 null
 * @param selectedKeys 다중 선택으로 고른 항목의 키를 돌려주는 함수. 다중 선택이 아니면 null
 * @param endSelection 다중 선택을 끝내고 기본 모드로 되돌리는 함수
 * @param reload 내용 보기 목록을 다시 읽는 함수. 작업 스코프에서 불린다
 */
class ArchiveEditStateHolder(
    private val archivePath: String,
    private val archiveAddUseCase: ArchiveAddUseCase,
    private val archiveEditUseCase: ArchiveEditUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    private val localNavigator: FileNavigatorUseCase,
    private val loadedContents: () -> ArchiveContents?,
    private val folderNames: () -> List<String>,
    private val loadedFolder: (names: List<String>) -> ArchiveFolder?,
    private val selectedKeys: () -> Set<ArchiveEntryKey>?,
    private val endSelection: () -> Unit,
    private val reload: () -> Unit,
) {

    /** 이 압축 파일이 항목을 넣을 수 있는 형식인지. 이름으로 정하므로 화면이 열릴 때 한 번 정한다. */
    val isAddable: Boolean = archiveAddUseCase.canAddTo(archivePath)

    /** 이 압축 파일이 항목을 고칠 수 있는 형식인지. 이름으로 정하므로 화면이 열릴 때 한 번 정한다. */
    val isEditable: Boolean = archiveEditUseCase.canEdit(archivePath)

    /** 항목 이름 변경의 검증·같은 이름 판정·덮어쓰기 확인 흐름. */
    private val naming = ArchiveEntryNamingStateHolder(archiveEditUseCase, conflictCheckUseCase)

    /** 같은 이름의 항목이 있어 덮어쓰기 확인을 기다리는 이름 변경. */
    val pendingRename: StateFlow<PendingRename?> = naming.pendingRename

    /**
     * 하나만 고른 다중 선택을 이름 변경 대상으로 꺼내고, 같은 갱신에서 기본 모드로 되돌린다. 꺼낸 값은 고른 폴더와 목록 식별값을 함께 담는다.
     * @return 고른 항목. 하나만 고른 다중 선택이 아니거나 목록을 다 읽지 않았거나 고칠 수 없는 압축 파일이면 상태를 바꾸지 않고 null
     */
    fun submitRename(): ArchiveEntryTarget? =
        submitEdit(pick = { it.singleOrNull() }) { listing, folder, key -> ArchiveEntryTarget(archivePath, listing, folder, key) }

    /**
     * [row]를 [name]으로 바꿀 때의 위반 규칙 집합을 반환한다(같은 폴더에 종류가 다른 같은 이름 항목 포함).
     * @param row 이름을 바꿀 행
     * @param name 사용자가 입력한 새 이름
     * @return 위반한 규칙의 집합. 지금 폴더의 목록이 없으면 판정할 수 없다는 오류
     */
    fun validateRename(row: ArchiveEntryRow, name: String): Set<FileNameError> {
        val folder = loadedFolder(folderNames()) ?: return setOf(FileNameError.UNVERIFIABLE_LOCATION)
        return naming.validate(folder, row.key, name)
    }

    /**
     * [target]의 이름을 [name]으로 바꾼다. 같은 이름의 같은 종류 항목이 있으면 덮어쓰기 확인([pendingRename])을 기다린다.
     * 꺼낸 뒤 목록을 다시 읽었으면 같은 이름을 판정하지 않고 실행한다 — 압축 파일이 바뀌었으면 실행이 실패로 알린다.
     * 끝나면 목록을 다시 읽고, 로컬 목록도 다시 조회한다(압축 파일 크기가 바뀐다).
     * @param target 선택에서 꺼낸 이름 변경 대상
     * @param name 새 이름
     */
    fun rename(target: ArchiveEntryTarget, name: String) {
        val execute: (Boolean) -> Unit = { overwrite -> archiveEditUseCase.rename(target, name, overwrite, ::refreshAfterWrite) }
        val loaded = loadedContents()?.takeIf { it.listing == target.listing }
        val folder = loaded?.root?.folderAt(target.folderNames)
        val entry = folder?.entries?.firstOrNull { it.key == target.key } ?: return execute(false)
        naming.request(folder, target.key, entry.isDirectory, name, execute)
    }

    /** 확인을 기다리는 이름 변경을 덮어쓰기로 실행한다. */
    fun confirmRename() = naming.confirm()

    /** 확인을 기다리는 이름 변경을 취소한다. */
    fun cancelRename() = naming.cancel()

    /**
     * 다중 선택으로 고른 항목을 삭제 대상으로 꺼내고, 같은 갱신에서 기본 모드로 되돌린다. 꺼낸 값은 고른 폴더와 목록 식별값을 함께 담는다.
     * @return 고른 항목. 하나 이상 고른 다중 선택이 아니거나 목록을 다 읽지 않았거나 고칠 수 없는 압축 파일이면 상태를 바꾸지 않고 null
     */
    fun submitDelete(): ArchiveEntrySelection? = submitSelection()

    /**
     * [selection]으로 고른 항목을 지운다. 끝나면 목록을 다시 읽고, 로컬 목록도 다시 조회한다(압축 파일 크기가 바뀐다).
     * @param selection 선택에서 꺼낸 삭제 대상
     */
    fun delete(selection: ArchiveEntrySelection) = archiveEditUseCase.delete(selection, ::refreshAfterWrite)

    /**
     * 다중 선택으로 고른 항목을 이동 대상으로 꺼내고, 같은 갱신에서 기본 모드로 되돌린다. 꺼낸 값은 고른 폴더와 목록 식별값을 함께 담는다.
     * @return 고른 항목. 하나 이상 고른 다중 선택이 아니거나 목록을 다 읽지 않았거나 고칠 수 없는 압축 파일이면 상태를 바꾸지 않고 null
     */
    fun submitMove(): ArchiveEntrySelection? = submitSelection()

    /**
     * [selection]으로 고른 항목을 [destination] 폴더로 옮긴다. 끝나면 목록을 다시 읽고, 로컬 목록도 다시 조회한다(압축 파일 크기가 바뀐다).
     * @param selection 선택에서 꺼낸 이동 대상
     * @param destination 옮겨 갈 폴더의 이름들(루트부터)
     */
    fun move(selection: ArchiveEntrySelection, destination: List<String>) = archiveEditUseCase.move(selection, destination, ::refreshAfterWrite)

    /**
     * 고르는 화면에서 고른 로컬 항목을 고른 폴더에 넣는다. 넣을 수 있는 압축 파일이고 목록을 다 읽었을 때만 [take]로 대상을 꺼낸다 — 넣을 수 없는데 선택만 비우지 않도록.
     * 추가가 끝나면 목록을 다시 읽어 넣은 항목을 보이고, 로컬 목록도 다시 조회한다(압축 파일 크기가 바뀐다).
     * @param take 고르는 화면의 선택과 넣을 폴더를 꺼내는 함수. 꺼낼 선택이 없으면 null
     */
    fun addPicked(take: () -> PickedEntries?) {
        if (!isAddable || loadedContents() == null) return
        val picked = take() ?: return
        val sources = picked.selection.items.mapTo(LinkedHashSet()) { it.path }
        archiveAddUseCase.add(sources, archivePath, picked.targetFolder, ::refreshAfterWrite)
    }

    /** 하나 이상 고른 다중 선택을 여러 항목 작업(삭제·이동)의 대상으로 꺼낸다([submitEdit]). */
    private fun submitSelection(): ArchiveEntrySelection? =
        submitEdit(pick = { keys -> keys.takeIf { it.isNotEmpty() } }) { listing, folder, keys -> ArchiveEntrySelection(archivePath, listing, folder, keys) }

    /**
     * 고칠 수 있는 압축 파일이고 목록을 다 읽었으며 [pick]이 고른 키에서 대상을 고르면, 선택을 끝내고 [build]로 만든 대상을 돌려준다.
     * @param pick 다중 선택으로 고른 키에서 작업 대상의 키를 고르는 함수. 이 작업의 대상이 아니면 null
     * @param build 목록 식별값·지금 폴더(루트부터의 이름들)·고른 키로 작업 대상을 만드는 함수
     * @return 작업 대상. 꺼낼 수 없으면 상태를 바꾸지 않고 null
     */
    private fun <K, T> submitEdit(pick: (Set<ArchiveEntryKey>) -> K?, build: (ArchiveListingId, List<String>, K) -> T): T? {
        if (!isEditable) return null
        val picked = selectedKeys()?.let(pick) ?: return null
        val loaded = loadedContents() ?: return null
        endSelection()
        return build(loaded.listing, folderNames().toList(), picked)
    }

    /** 압축 파일을 바꾼 작업이 끝난 뒤 목록을 다시 읽고, 로컬 목록도 다시 조회한다(압축 파일 크기가 바뀐다). */
    private suspend fun refreshAfterWrite() {
        reload()
        localNavigator.refresh()
    }
}
