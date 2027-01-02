package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteRootNavigator

class RemoteConnectionUseCase(
    private val controller: RemoteConnectionController,
    private val rootNavigator: RemoteRootNavigator,
    private val attemptListener: ConnectAttemptListener
) {
    suspend fun connectAndNavigate(server: RemoteServer): ConnectResult {
        attemptListener.connectionStarted()
        if (server.port !in RemoteServer.PORT_RANGE) return ConnectResult.Failed(ConnectFailureReason.InvalidPort)
        val result = controller.connect(server)
        if (result == ConnectResult.Connected) rootNavigator.navigateToRoot(server)
        return result
    }
}
