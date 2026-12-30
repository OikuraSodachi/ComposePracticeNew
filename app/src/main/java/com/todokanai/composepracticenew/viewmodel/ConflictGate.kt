package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class ConflictGate(scope: CoroutineScope) {

    private val queue = MutableStateFlow<List<Waiting>>(emptyList())

    val pending: StateFlow<PendingConflict?> = queue
        .map { it.firstOrNull()?.conflict }
        .stateIn(scope, SharingStarted.Eagerly, null)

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
        val waiting = Waiting(PendingConflict(nextId++, targets, conflicts, collisions), onCancel, execute)
        queue.update { it + waiting }
        return false
    }

    fun resolve(conflictId: Long, resolution: ConflictResolution): Boolean {
        val front = queue.value.firstOrNull()?.takeIf { it.conflict.id == conflictId } ?: return false
        queue.update { it - front }
        return when (resolution) {
            ConflictResolution.OVERWRITE -> { front.execute(emptyList()); true }
            ConflictResolution.SKIP -> { front.execute(front.conflict.conflicts); true }
            ConflictResolution.CANCEL -> { front.onCancel(); false }
        }
    }

    fun discardAll() { queue.value = emptyList() }

    private class Waiting(
        val conflict: PendingConflict,
        val onCancel: () -> Unit,
        val execute: (skip: List<FileHolderItem>) -> Unit
    )
}
