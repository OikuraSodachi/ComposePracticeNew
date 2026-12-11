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
 * 넣거나 고칠 수 없는 압축 파일이면 대상을 꺼내지 않는다 — 바꿀 수 없는데 선택만 비우지 않도록.
 * @param reload 작업 스코프에서 불린다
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

    /** 이름으로 정하므로 화면이 열릴 때 한 번 정한다. */
    val isAddable: Boolean = archiveAddUseCase.canAddTo(archivePath)

    /** 이름으로 정하므로 화면이 열릴 때 한 번 정한다. */
    val isEditable: Boolean = archiveEditUseCase.canEdit(archivePath)

    private val naming = ArchiveEntryNamingStateHolder(archiveEditUseCase, conflictCheckUseCase)

    val pendingRename: StateFlow<PendingRename?> = naming.pendingRename

    fun submitRename(): ArchiveEntryTarget? =
        submitEdit(pick = { it.singleOrNull() }) { listing, folder, key -> ArchiveEntryTarget(archivePath, listing, folder, key) }

    fun validateRename(row: ArchiveEntryRow, name: String): Set<FileNameError> {
        val folder = loadedFolder(folderNames()) ?: return setOf(FileNameError.UNVERIFIABLE_LOCATION)
        return naming.validate(folder, row.key, name)
    }

    /** 꺼낸 뒤 목록을 다시 읽었으면 같은 이름을 판정하지 않는다 — 압축 파일이 바뀌었으면 실행이 실패로 알린다. */
    fun rename(target: ArchiveEntryTarget, name: String) {
        val execute: (Boolean) -> Unit = { overwrite -> archiveEditUseCase.rename(target, name, overwrite, ::refreshAfterWrite) }
        val loaded = loadedContents()?.takeIf { it.listing == target.listing }
        val folder = loaded?.root?.folderAt(target.folderNames)
        val entry = folder?.entries?.firstOrNull { it.key == target.key } ?: return execute(false)
        naming.request(folder, target.key, entry.isDirectory, name, execute)
    }

    fun confirmRename() = naming.confirm()

    fun cancelRename() = naming.cancel()

    fun submitDelete(): ArchiveEntrySelection? = submitSelection()

    fun delete(selection: ArchiveEntrySelection) = archiveEditUseCase.delete(selection, ::refreshAfterWrite)

    fun submitMove(): ArchiveEntrySelection? = submitSelection()

    fun move(selection: ArchiveEntrySelection, destination: List<String>) = archiveEditUseCase.move(selection, destination, ::refreshAfterWrite)

    /**
     * 넣을 수 있는 압축 파일이고 목록을 다 읽었을 때만 [take]로 대상을 꺼낸다 — 넣을 수 없는데 선택만 비우지 않도록. / 추가가 끝나면 로컬 목록을 다시 조회한다(압축 파일 크기가 바뀐다).
     */
    fun addPicked(take: () -> PickedEntries?) {
        if (!isAddable || loadedContents() == null) return
        val picked = take() ?: return
        val sources = picked.selection.items.mapTo(LinkedHashSet()) { it.path }
        archiveAddUseCase.add(sources, archivePath, picked.targetFolder, ::refreshAfterWrite)
    }

    private fun submitSelection(): ArchiveEntrySelection? =
        submitEdit(pick = { keys -> keys.takeIf { it.isNotEmpty() } }) { listing, folder, keys -> ArchiveEntrySelection(archivePath, listing, folder, keys) }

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
