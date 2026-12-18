package com.todokanai.composepracticenew.service

import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.usecase.RemoteConnectionDropUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ConnectionServicePolicy @Inject constructor(
    private val connectionStateUseCase: RemoteConnectionStateUseCase,
    private val connectionDropUseCase: RemoteConnectionDropUseCase
) {

    val startRequests: Flow<String> = connectionStateUseCase.connectionState
        .map { (it as? RemoteConnectionState.Connected)?.serverName }
        .distinctUntilChanged()
        .filterNotNull()

    suspend fun awaitStop() {
        connectionStateUseCase.connectionState.first { it !is RemoteConnectionState.Connected }
    }

    suspend fun endProtection(): Boolean = connectionDropUseCase.drop()
}
