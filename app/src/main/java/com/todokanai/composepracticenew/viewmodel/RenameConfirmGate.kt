package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.ui.model.PendingRename
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class RenameConfirmGate(scope: CoroutineScope) {

    private val waiting = MutableStateFlow<Waiting?>(null)

    val pending: StateFlow<PendingRename?> = waiting
        .map { it?.rename }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun request(newName: String, conflict: RenameConflict, overwrite: RenameOverwrite, execute: (OnNameTaken) -> Unit) {
        if (waiting.value != null) return
        when (conflict) {
            RenameConflict.FILE, RenameConflict.FOLDER ->
                waiting.value = Waiting(PendingRename(newName, overwrite), execute)
            RenameConflict.NONE, RenameConflict.TYPE_MISMATCH -> execute(OnNameTaken.FAIL)
        }
    }

    fun confirm() {
        val confirmed = waiting.value
        waiting.value = null
        confirmed?.execute?.invoke(OnNameTaken.OVERWRITE)
    }

    fun cancel() { waiting.value = null }

    private class Waiting(
        val rename: PendingRename,
        val execute: (OnNameTaken) -> Unit
    )
}
