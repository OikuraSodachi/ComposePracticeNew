package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConflictGate {

    private val _pending = MutableStateFlow<PendingConflict?>(null)
    val pending: StateFlow<PendingConflict?> = _pending.asStateFlow()

    private val queue = ArrayDeque<Waiting>()

    private var nextId = 0L

    fun request(
        targets: List<FileHolderItem>,
        conflicts: List<FileHolderItem>,
        collisions: List<NameCollisionGroup>,
        onCancel: () -> Unit,
        execute: (skip: List<FileHolderItem>) -> Unit
    ): Boolean {
        if (conflicts.isEmpty() && collisions.isEmpty()) {
            execute(emptyList())
            return true
        }
        queue.addLast(Waiting(PendingConflict(nextId++, targets, conflicts, collisions), onCancel, execute))
        showFront()
        return false
    }

    fun resolve(conflictId: Long, resolution: ConflictResolution): Boolean {
        if (queue.firstOrNull()?.conflict?.id != conflictId) return false
        val front = queue.removeFirst()
        showFront()
        return when (resolution) {
            ConflictResolution.OVERWRITE -> { front.execute(emptyList()); true }
            ConflictResolution.SKIP -> { front.execute(front.conflict.conflicts); true }
            ConflictResolution.CANCEL -> { front.onCancel(); false }
        }
    }

    fun discardAll() {
        queue.clear()
        showFront()
    }

    private fun showFront() {
        _pending.value = queue.firstOrNull()?.conflict
    }

    private class Waiting(
        val conflict: PendingConflict,
        val onCancel: () -> Unit,
        val execute: (skip: List<FileHolderItem>) -> Unit
    )
}
