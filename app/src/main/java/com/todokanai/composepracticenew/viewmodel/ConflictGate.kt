package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 확인을 기다리는 요청은 줄을 세워 먼저 들어온 것부터 하나씩 묻는다 — 따로 시작한 작업의 확인이 겹쳐도 어느 요청도 버리지 않는다. / ViewModel이 구성(composition)으로 보유해 대기 상태가 구성 변경 후에도 유지된다.
 */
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

    /** 지금 확인을 기다리는 충돌이 아니면 무시한다 — 연타한 두 번째 선택이 줄의 다음 충돌에 적용되지 않도록. */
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

    /** 작업이 더는 성공할 수 없을 때(원격 세션 끊김) 쓰므로 취소 처리도 하지 않는다. */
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
