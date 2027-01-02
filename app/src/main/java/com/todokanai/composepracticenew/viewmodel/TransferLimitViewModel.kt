package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.ui.model.TransferLimitUiState
import com.todokanai.composepracticenew.usecase.TransferLimitUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class TransferLimitViewModel @Inject constructor(
    private val useCase: TransferLimitUseCase
) : ViewModel() {

    val uiState: StateFlow<TransferLimitUiState?> = useCase.limits
        .map(::uiStateOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onLimitChange(direction: TransferDirection, limit: TransferRateLimit) = useCase.save(direction, limit)

    private fun uiStateOf(stored: StoredTransferLimits): TransferLimitUiState = when (stored) {
        is StoredTransferLimits.Loaded -> TransferLimitUiState.Loaded(stored.limits)
        StoredTransferLimits.Unreadable -> TransferLimitUiState.Unreadable
    }
}
