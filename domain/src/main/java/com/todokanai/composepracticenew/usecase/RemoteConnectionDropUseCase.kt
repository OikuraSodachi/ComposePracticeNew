package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository

/**
 * 끊김 알림이 나가므로 앱이 요청한 종료에는 쓰지 않는다 — 그쪽은 [RemoteDisconnectUseCase]다(#453).
 */
class RemoteConnectionDropUseCase(private val repo: RemoteConnectionRepository) {

    suspend fun drop(): Boolean = repo.drop()
}
