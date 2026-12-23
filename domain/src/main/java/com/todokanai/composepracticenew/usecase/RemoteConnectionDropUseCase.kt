package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.RemoteConnectionController

/** 끊김 알림이 나가므로 앱이 요청한 종료에는 쓰지 않는다 — 그쪽은 [RemoteDisconnectUseCase]다. */
class RemoteConnectionDropUseCase(private val controller: RemoteConnectionController) {

    suspend fun drop(): Boolean = controller.drop()
}
