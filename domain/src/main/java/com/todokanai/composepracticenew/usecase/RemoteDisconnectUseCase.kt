package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.RemoteConnectionController

/** 종료한 연결은 [com.todokanai.composepracticenew.model.RemoteConnectionState.Disconnected]가 된다. */
class RemoteDisconnectUseCase(private val controller: RemoteConnectionController) {

    suspend fun disconnect() = controller.disconnect()
}
