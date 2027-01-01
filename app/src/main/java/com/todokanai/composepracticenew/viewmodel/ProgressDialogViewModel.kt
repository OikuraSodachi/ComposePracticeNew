package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.DefaultDispatcher
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.notification.fileOperationTypeOf
import com.todokanai.composepracticenew.tools.PendingRequest
import com.todokanai.composepracticenew.ui.model.ShownProgress
import com.todokanai.composepracticenew.ui.model.toModel
import com.todokanai.composepracticenew.usecase.CancelOperationUseCase
import com.todokanai.composepracticenew.usecase.ProgressUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class ProgressDialogViewModel @Inject constructor(
    progressUseCase: ProgressUseCase,
    private val cancelOperationUseCase: CancelOperationUseCase,
    private val remoteSessionCheckUseCase: RemoteSessionCheckUseCase,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val dialogSelection = MutableStateFlow(
        ProgressDialogSelection.startingWith(activeIdsOf(progressUseCase.progressMap.value))
    )

    val shownProgress: StateFlow<ShownProgress?> =
        combine(progressUseCase.progressMap, dialogSelection.map { it.shownId }, ::shownProgressOf)
            .flowOn(defaultDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0),
                initialValue = null
            )

    private val pendingRemoteNavigation = PendingRequest<Unit>()

    val remoteProgressNavigation: StateFlow<Unit?> = pendingRemoteNavigation.request

    fun onRemoteProgressNavigationHandled() = pendingRemoteNavigation.consume(Unit)

    init {
        progressUseCase.progressMap
            .map(::activeIdsOf)
            .distinctUntilChanged()
            .onEach { activeIds -> dialogSelection.update { it.onActiveIdsChanged(activeIds) } }
            .launchIn(viewModelScope)
    }

    fun requestShowProgressDialog(operationTypeId: Int, instanceId: Int) {
        dialogSelection.update { it.show(instanceId) }
        if (shouldNavigateToRemote(operationTypeId)) {
            pendingRemoteNavigation.post(Unit)
        }
    }

    private fun shouldNavigateToRemote(operationTypeId: Int): Boolean =
        fileOperationTypeOf(operationTypeId)?.isRemote == true && remoteSessionCheckUseCase.hasSession()

    fun dismissProgressDialog(instanceId: Int) {
        dialogSelection.update { it.dismiss(instanceId) }
    }

    fun cancelOperation(instanceId: Int) {
        cancelOperationUseCase.cancel(instanceId)
    }

    private fun shownProgressOf(progressMap: Map<Int, ProgressState>, shownId: Int?): ShownProgress? {
        val state = shownId?.let(progressMap::get)?.takeIf(::isActive) ?: return null
        return ShownProgress(instanceId = shownId, progress = state.toModel())
    }

    private fun activeIdsOf(progressMap: Map<Int, ProgressState>): Set<Int> =
        progressMap.filterValues(::isActive).keys

    private fun isActive(state: ProgressState): Boolean = when (val phase = state.phase) {
        ProgressPhase.Starting, is IndeterminatePhase -> true
        is ProgressPhase.Counted -> phase.percent < 100
        is ProgressPhase.Bytes -> when (val amount = phase.amount) {
            is ByteAmount.Known -> amount.percent < 100
            is ByteAmount.PartlyUnknown -> true
        }
    }
}
