package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

class ArchiveEntryNamingStateHolder(
    scope: CoroutineScope,
    private val editUseCase: ArchiveEditUseCase,
    private val conflictCheckUseCase: ConflictCheckUseCase,
) {

    private val renameGate = RenameConfirmGate(scope)

    val pendingRename: StateFlow<PendingRename?> = renameGate.pending

    fun validate(folder: ArchiveFolder, target: ArchiveEntry, name: String): Set<FileNameError> {
        val errors = editUseCase.validateEntryName(name)
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, target, name)
        return if (conflict == RenameConflict.TYPE_MISMATCH) errors + FileNameError.EXISTS_AS_OTHER_TYPE else errors
    }

    fun request(folder: ArchiveFolder, target: ArchiveEntry, name: String, execute: (OnNameTaken) -> Unit) {
        val conflict = conflictCheckUseCase.findArchiveRenameConflict(folder, target, name)
        renameGate.request(name, conflict, editUseCase.renameOverwriteOf(target.isDirectory), execute)
    }

    fun confirm() = renameGate.confirm()

    fun cancel() = renameGate.cancel()
}
