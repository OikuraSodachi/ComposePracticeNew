package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.RemoteConnectionRepository

/** 종료한 연결은 [com.todokanai.composepracticenew.model.RemoteConnectionState.Disconnected]가 된다. */
class RemoteDisconnectUseCase(private val repo: RemoteConnectionRepository) {

    suspend fun disconnect() = repo.disconnect()
}
