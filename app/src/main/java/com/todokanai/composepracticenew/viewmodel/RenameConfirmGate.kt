package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.ui.model.PendingRename
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel이 구성(composition)으로 보유해 확인 대기 상태가 구성 변경 후에도 유지된다.
 */
class RenameConfirmGate {

    private val _pending = MutableStateFlow<PendingRename?>(null)
    val pending: StateFlow<PendingRename?> = _pending.asStateFlow()

    private var waiting: Waiting? = null

    /**
     * 종류가 다른 겹침([RenameConflict.TYPE_MISMATCH])도 덮어쓰지 않는 실행으로 넘겨, 실행 계층이 거부하고 오류를 알리게 한다. / 이미 확인을 기다리는 요청이 있으면 새 요청은 무시한다 — 대기 중인 요청이 사용자 확인 없이 바뀌지 않게 한다.
     */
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
