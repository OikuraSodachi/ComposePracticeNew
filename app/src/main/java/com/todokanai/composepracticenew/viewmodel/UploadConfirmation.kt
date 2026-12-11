package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.UploadConflictCheckUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class UploadConfirmation(
    private val scope: CoroutineScope,
    private val uploadConflictCheckUseCase: UploadConflictCheckUseCase,
    private val remoteNavigator: FileNavigatorUseCase,
    private val restoreReceiving: (SelectionState.Receiving<SelectMode.Upload>) -> Unit,
    private val upload: (items: List<FileHolderItem>, remoteDestPath: String) -> Unit,
) {

    private val gate = ConflictGate()
    val conflict: StateFlow<PendingConflict?> = gate.pending

    /** 진행 중인 업로드 전 겹침 확인들의 부모 Job. 원격 세션이 끊기면 이 아래의 확인을 모두 멈춘다. */
    private val checks = SupervisorJob(scope.coroutineContext[Job])

    private val runningChecks = MutableStateFlow<List<RunningCheck>>(emptyList())

    private var nextCheckId = 0L

    /** 표시와 [cancelCheck]의 대상 지정 전용이며, 확인 흐름의 판단에는 쓰지 않는다. */
    val frontCheckId: StateFlow<Long?> = runningChecks
        .map { it.firstOrNull()?.id }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun confirm(waiting: SelectionState.Receiving<SelectMode.Upload>) {
        val job = scope.launch(checks, start = CoroutineStart.LAZY) {
            val checked = uploadConflictCheckUseCase.findConflicts(waiting.transfer.pending, remoteNavigator, nameOf = { it.name }, pathOf = { it.path })
            // 확인을 마친 직후 취소됐을 수 있다 — 취소한 업로드를 묻거나 올리지 않도록 이어 가기 전에 확인한다
            ensureActive()
            if (checked == null) {
                restoreReceiving(waiting)
                return@launch
            }
            gate.request(
                waiting.transfer.pending,
                checked.conflicts,
                checked.collisions.map(NameCollisionGroup::from),
                onCancel = { restoreReceiving(waiting) },
            ) { skip -> upload(waiting.transfer.pending.excluding(skip), checked.destinationPath) }
        }
        val check = RunningCheck(nextCheckId++, waiting, job)
        runningChecks.update { it + check }
        job.invokeOnCompletion { runningChecks.update { it - check } }
        job.start()
    }

    /**
     * 대기 목록은 멈춘 확인이 끝나기를 기다리지 않고 여기서 돌려놓는다 — 확인의 정리 코드에서 돌려놓으면 세션 끊김으로 멈춘 확인도 끊긴 뒤에 대기를 되살린다. / 그 확인이 이미 끝났거나 멈췄으면 아무것도 하지 않는다 — 연타한 두 번째 취소가 다음 확인을 멈추지 않도록.
     */
    fun cancelCheck(checkId: Long) {
        val check = runningChecks.value.firstOrNull { it.id == checkId } ?: return
        check.job.cancel()
        runningChecks.update { it - check }
        restoreReceiving(check.waiting)
    }

    fun resolve(conflictId: Long, resolution: ConflictResolution) { gate.resolve(conflictId, resolution) }

    /** 업로드가 더는 성공할 수 없을 때(원격 세션 끊김) 쓰므로 대기 목록은 돌려놓지 않는다. */
    fun discardAll() {
        checks.cancelChildren()
        runningChecks.value = emptyList()
        gate.discardAll()
    }

    /**
     * 같은 대기 목록을 두 번 확인하지 않으므로 인스턴스로 구분한다.
     */
    private class RunningCheck(val id: Long, val waiting: SelectionState.Receiving<SelectMode.Upload>, val job: Job)

    private fun List<FileHolderItem>.excluding(skip: List<FileHolderItem>): List<FileHolderItem> {
        val skipPaths = skip.mapTo(HashSet()) { it.path }
        return filter { it.path !in skipPaths }
    }
}
