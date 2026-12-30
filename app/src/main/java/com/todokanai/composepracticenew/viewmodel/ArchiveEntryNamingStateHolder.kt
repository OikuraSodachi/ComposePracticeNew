package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.FileNameError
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
