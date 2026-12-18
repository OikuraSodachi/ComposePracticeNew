package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.ui.model.PendingRename
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RenameConfirmGate {

    private val _pending = MutableStateFlow<PendingRename?>(null)
    val pending: StateFlow<PendingRename?> = _pending.asStateFlow()

    private var waiting: Waiting? = null

    fun request(newName: String, conflict: RenameConflict, overwrite: RenameOverwrite, execute: (overwrite: Boolean) -> Unit) {
        if (waiting != null) return
        when (conflict) {
            RenameConflict.FILE, RenameConflict.FOLDER -> show(Waiting(PendingRename(newName, overwrite), execute))
            RenameConflict.NONE, RenameConflict.TYPE_MISMATCH -> execute(false)
        }
    }

    fun confirm() {
        val confirmed = waiting
        show(null)
        confirmed?.execute?.invoke(true)
    }

    fun cancel() = show(null)

    private fun show(next: Waiting?) {
        waiting = next
        _pending.value = next?.rename
    }

    private class Waiting(
        val rename: PendingRename,
        val execute: (overwrite: Boolean) -> Unit
    )
}
