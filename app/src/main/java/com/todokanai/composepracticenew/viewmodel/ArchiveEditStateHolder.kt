package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NonEmptySet
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

class ArchiveEditStateHolder(
    scope: CoroutineScope,
    private val archivePath: String,
    private val archiveAddUseCase: ArchiveAddUseCase,
    private val archiveEditUseCase: ArchiveEditUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    private val localNavigator: FileNavigatorUseCase,
    private val reader: ArchiveViewReader,
    private val selection: ArchiveSelectionStateHolder,
    private val reload: () -> Unit,
) {

    val isAddable: Boolean = archiveAddUseCase.canAddTo(archivePath)

    private val isEditable: Boolean = archiveEditUseCase.canEdit(archivePath)

    private val naming = ArchiveEntryNamingStateHolder(scope, archiveEditUseCase, conflictCheckUseCase)

    val pendingRename: StateFlow<PendingRename?> = naming.pendingRename

    fun actionsFor(keys: Set<ArchiveEntryKey>): ArchiveEditActions = ArchiveEditActions(
        canRename = isEditable && renameKeyOf(keys) != null,
        canMove = isEditable && moveKeysOf(keys) != null,
        canDelete = isEditable && deleteKeysOf(keys) != null,
    )

    fun submitRename(): ArchiveEntryTarget? = selection.takeSelected { keys ->
        targetOf(keys, ::renameKeyOf) { listing, folderPath, key -> ArchiveEntryTarget(archivePath, listing, folderPath, key) }
    }

    fun validateRename(row: ArchiveEntryRow, name: String): Set<FileNameError> {
        val folder = reader.folderAt(reader.folderPath) ?: return setOf(FileNameError.UNVERIFIABLE_LOCATION)
        val entry = folder.entryOf(row.key.toDomain()) ?: return setOf(FileNameError.UNVERIFIABLE_LOCATION)
        return naming.validate(folder, entry, name)
    }

    fun rename(target: ArchiveEntryTarget, name: String) {
        val execute: (OnNameTaken) -> Unit = { onNameTaken -> archiveEditUseCase.rename(target, name, onNameTaken, ::refreshAfterWrite) }
        val loaded = reader.contents?.takeIf { it.listing == target.listing }
        val folder = loaded?.root?.folderAt(target.folderPath)
        val entry = folder?.entryOf(target.key) ?: return execute(OnNameTaken.FAIL)
        naming.request(folder, entry, name, execute)
    }

    fun confirmRename() = naming.confirm()

    fun cancelRename() = naming.cancel()

    fun submitDelete(): ArchiveEntrySelection<ArchiveEntryKey>? = selection.takeSelected { keys -> selectionOf(keys, ::deleteKeysOf) }

    fun delete(target: ArchiveEntrySelection<ArchiveEntryKey>) = archiveEditUseCase.delete(target, ::refreshAfterWrite)

    fun startMove() = selection.startMoving { keys -> selectionOf(keys, ::moveKeysOf) }

    fun confirmMove() {
        val moving = selection.takeMoving() ?: return
        archiveEditUseCase.move(moving, reader.folderPath, ::refreshAfterWrite)
    }

    fun cancelMove() = selection.cancelMoving()

    fun addPicked(take: () -> PickedEntries?) {
        if (!isAddable || reader.contents == null) return
        val picked = take() ?: return
        val sources = picked.selection.items.mapTo(LinkedHashSet()) { it.path }.toNonEmptySetOrNull() ?: return
        archiveAddUseCase.add(sources, archivePath, picked.targetFolder, ::refreshAfterWrite)
    }

    private fun ArchiveFolder.entryOf(key: ArchiveEntryKey): ArchiveEntry? = entries.firstOrNull { it.key == key }

    private fun renameKeyOf(keys: Set<ArchiveEntryKey>): ArchiveEntryKey.Placed? = keys.singleOrNull() as? ArchiveEntryKey.Placed

    private fun moveKeysOf(keys: Set<ArchiveEntryKey>): NonEmptySet<ArchiveEntryKey.Placed>? =
        keys.filterIsInstanceTo(LinkedHashSet<ArchiveEntryKey.Placed>()).takeIf { it.size == keys.size }?.toNonEmptySetOrNull()

    private fun deleteKeysOf(keys: Set<ArchiveEntryKey>): NonEmptySet<ArchiveEntryKey>? = keys.toNonEmptySetOrNull()

    private fun <K : ArchiveEntryKey> selectionOf(
        keys: Set<ArchiveEntryKey>,
        pick: (Set<ArchiveEntryKey>) -> NonEmptySet<K>?,
    ): ArchiveEntrySelection<K>? =
        targetOf(keys, pick) { listing, folderPath, picked -> ArchiveEntrySelection(archivePath, listing, folderPath, picked) }

    private fun <K : Any, T : Any> targetOf(
        keys: Set<ArchiveEntryKey>,
        pick: (Set<ArchiveEntryKey>) -> K?,
        build: (ArchiveListingId, ArchiveFolderPath, K) -> T,
    ): T? {
        if (!isEditable) return null
        val loaded = reader.contents ?: return null
        return pick(keys)?.let { build(loaded.listing, reader.folderPath, it) }
    }

    private suspend fun refreshAfterWrite() {
        reload()
        localNavigator.refresh()
    }
}

data class ArchiveEditActions(val canRename: Boolean, val canMove: Boolean, val canDelete: Boolean)
