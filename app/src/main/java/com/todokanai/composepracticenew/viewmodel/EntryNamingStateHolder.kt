package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class EntryNamingStateHolder(
    scope: CoroutineScope,
    private val validateEntryName: (name: String, location: NameLocation) -> Set<FileNameError>,
    private val renameOverwriteOf: (isDirectory: Boolean) -> RenameOverwrite,
    private val conflictCheckUseCase: ConflictCheckUseCase,
    private val folder: FileNavigatorUseCase,
    private val folderNames: NewFolderNameDefaults,
) {

    private val renameGate = RenameConfirmGate(scope)

    val pendingRename: StateFlow<PendingRename?> = renameGate.pending

    fun validateRename(item: FileHolderItem, name: String): Set<FileNameError> {
        val errors = validateEntryName(name, NameLocation.RenameOf(item.path))
        val conflict = conflictCheckUseCase.previewRenameConflict(
            targetPath = item.path,
            targetIsDirectory = item.isDirectory,
            newName = name,
            folder = folder,
        )
        return if (conflict == RenameConflict.TYPE_MISMATCH) errors + FileNameError.EXISTS_AS_OTHER_TYPE else errors
    }

    fun requestRename(item: FileHolderItem, name: String, execute: (OnNameTaken) -> Unit) {
        val conflict = renameConflictOf(item, name) ?: return
        renameGate.request(name, conflict, renameOverwriteOf(item.isDirectory), execute)
    }

    fun confirmRename() = renameGate.confirm()

    fun cancelRename() = renameGate.cancel()

    val newFolderTarget: StateFlow<String?> = folder.currentPathFlow
        .stateIn(scope, SharingStarted.Eagerly, folder.currentPath)

    fun suggestNewFolderName(): String = conflictCheckUseCase.suggestNewEntryName(
        baseName = folderNames.defaultNewFolderName,
        extension = "",
        folder = folder,
    )

    fun validateNewFolderName(target: String, name: String): Set<FileNameError> = validateEntryName(name, NameLocation.NewIn(target))

    private fun renameConflictOf(item: FileHolderItem, name: String): RenameConflict? =
        conflictCheckUseCase.findRenameConflict(
            targetPath = item.path,
            targetIsDirectory = item.isDirectory,
            newName = name,
            folder = folder,
        )
}
