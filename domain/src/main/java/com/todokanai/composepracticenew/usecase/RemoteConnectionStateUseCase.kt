package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import kotlinx.coroutines.flow.StateFlow

class RemoteConnectionStateUseCase(repo: RemoteConnectionRepository) {

    val isConnecting: StateFlow<Boolean> = repo.isConnecting

    val connectionState: StateFlow<RemoteConnectionState> = repo.connectionState
}
