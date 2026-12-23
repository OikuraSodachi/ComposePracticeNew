package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NonEmptySet
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.flow.StateFlow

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

    val isAddable: Boolean = archiveAddUseCase.canAddTo(archivePath)

    private val isEditable: Boolean = archiveEditUseCase.canEdit(archivePath)

    private val naming = ArchiveEntryNamingStateHolder(archiveEditUseCase, conflictCheckUseCase)

    val pendingRename: StateFlow<PendingRename?> = naming.pendingRename

    fun actionsFor(keys: Set<ArchiveEntryKey>): ArchiveEditActions = ArchiveEditActions(
        canRename = isEditable && renameKeyOf(keys) != null,
        canMove = isEditable && moveKeysOf(keys) != null,
        canDelete = isEditable && deleteKeysOf(keys) != null,
    )

    fun submitRename(): ArchiveEntryTarget? =
        submitEdit(pick = ::renameKeyOf) { listing, folder, key -> ArchiveEntryTarget(archivePath, listing, folder, key) }

    fun validateRename(row: ArchiveEntryRow, name: String): Set<FileNameError> {
        val folder = loadedFolder(folderNames()) ?: return setOf(FileNameError.UNVERIFIABLE_LOCATION)
        return naming.validate(folder, row.key, name)
    }

    fun rename(target: ArchiveEntryTarget, name: String) {
        val execute: (Boolean) -> Unit = { overwrite -> archiveEditUseCase.rename(target, name, overwrite, ::refreshAfterWrite) }
        val loaded = loadedContents()?.takeIf { it.listing == target.listing }
        val folder = loaded?.root?.folderAt(target.folderNames)
        val entry = folder?.entries?.firstOrNull { it.key == target.key } ?: return execute(false)
        naming.request(folder, target.key, entry.isDirectory, name, execute)
    }

    fun confirmRename() = naming.confirm()

    fun cancelRename() = naming.cancel()

    fun submitDelete(): ArchiveEntrySelection<ArchiveEntryKey>? = submitSelection(::deleteKeysOf)

    fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>) = archiveEditUseCase.delete(selection, ::refreshAfterWrite)

    fun submitMove(): ArchiveEntrySelection<ArchiveEntryKey.Placed>? = submitSelection(::moveKeysOf)

    fun move(selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>, destination: List<String>) = archiveEditUseCase.move(selection, destination, ::refreshAfterWrite)

    fun addPicked(take: () -> PickedEntries?) {
        if (!isAddable || loadedContents() == null) return
        val picked = take() ?: return
        val sources = picked.selection.items.mapTo(LinkedHashSet()) { it.path }.toNonEmptySetOrNull() ?: return
        archiveAddUseCase.add(sources, archivePath, picked.targetFolder, ::refreshAfterWrite)
    }

    private fun renameKeyOf(keys: Set<ArchiveEntryKey>): ArchiveEntryKey.Placed? = keys.singleOrNull() as? ArchiveEntryKey.Placed

    private fun moveKeysOf(keys: Set<ArchiveEntryKey>): NonEmptySet<ArchiveEntryKey.Placed>? =
        keys.filterIsInstanceTo(LinkedHashSet<ArchiveEntryKey.Placed>()).takeIf { it.size == keys.size }?.toNonEmptySetOrNull()

    private fun deleteKeysOf(keys: Set<ArchiveEntryKey>): NonEmptySet<ArchiveEntryKey>? = keys.toNonEmptySetOrNull()

    private fun <K : ArchiveEntryKey> submitSelection(pick: (Set<ArchiveEntryKey>) -> NonEmptySet<K>?): ArchiveEntrySelection<K>? =
        submitEdit(pick) { listing, folder, keys -> ArchiveEntrySelection(archivePath, listing, folder, keys) }

    private fun <K, T> submitEdit(pick: (Set<ArchiveEntryKey>) -> K?, build: (ArchiveListingId, List<String>, K) -> T): T? {
        if (!isEditable) return null
        val picked = selectedKeys()?.let(pick) ?: return null
        val loaded = loadedContents() ?: return null
        endSelection()
        return build(loaded.listing, folderNames().toList(), picked)
    }

    private suspend fun refreshAfterWrite() {
        reload()
        localNavigator.refresh()
    }
}

data class ArchiveEditActions(val canRename: Boolean, val canMove: Boolean, val canDelete: Boolean)
