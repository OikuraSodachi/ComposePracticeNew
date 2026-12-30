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

    private val gate = ConflictGate(scope)
    val conflict: StateFlow<PendingConflict?> = gate.pending

    private val checks = SupervisorJob(scope.coroutineContext[Job])

    private val runningChecks = MutableStateFlow<List<RunningCheck>>(emptyList())

    private var nextCheckId = 0L

    val frontCheckId: StateFlow<Long?> = runningChecks
        .map { it.firstOrNull()?.id }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun confirm(waiting: SelectionState.Receiving<SelectMode.Upload>) {
        val job = scope.launch(checks, start = CoroutineStart.LAZY) {
            val checked = uploadConflictCheckUseCase.findConflicts(waiting.transfer.pending, remoteNavigator, nameOf = { it.name }, pathOf = { it.path })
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

    fun cancelCheck(checkId: Long) {
        val check = runningChecks.value.firstOrNull { it.id == checkId } ?: return
        check.job.cancel()
        runningChecks.update { it - check }
        restoreReceiving(check.waiting)
    }

    fun resolve(conflictId: Long, resolution: ConflictResolution) { gate.resolve(conflictId, resolution) }

    fun discardAll() {
        checks.cancelChildren()
        runningChecks.value = emptyList()
        gate.discardAll()
    }

    private class RunningCheck(val id: Long, val waiting: SelectionState.Receiving<SelectMode.Upload>, val job: Job)

    private fun List<FileHolderItem>.excluding(skip: List<FileHolderItem>): List<FileHolderItem> {
        val skipPaths = skip.mapTo(HashSet()) { it.path }
        return filter { it.path !in skipPaths }
    }
}
