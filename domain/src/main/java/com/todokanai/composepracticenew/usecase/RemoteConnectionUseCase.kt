package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteRootNavigator

class RemoteConnectionUseCase(
    private val controller: RemoteConnectionController,
    private val rootNavigator: RemoteRootNavigator,
    private val attemptListener: ConnectAttemptListener
) {
    suspend fun connectAndNavigate(item: RemoteStorageItem): ConnectResult {
        attemptListener.connectionStarted()
        if (item.port !in RemoteStorageItem.PORT_RANGE) return ConnectResult.Failed(ConnectFailureReason.INVALID_PORT)
        val result = controller.connect(item)
        if (result == ConnectResult.Connected) rootNavigator.navigateToRoot(item)
        return result
    }
}
