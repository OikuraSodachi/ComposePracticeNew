package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RemoteSessionCheckUseCase(
    private val connection: RemoteConnectionRepository,
    private val notices: OperationNoticeReporter
) {
    fun hasSession(): Boolean = isSession(connection.connectionState.value)

    /** 연결된 원격 세션이 있는지를 내보낸다. 구독하면 현재 값을 바로 내보내고, 그 뒤에는 세션 유무가 바뀔 때만 내보낸다. */
    val sessionPresence: Flow<Boolean> = connection.connectionState
        .map(::isSession)
        .distinctUntilChanged()

    /**
     * 연결된 세션이 없으면 [NoticeMessage.NoRemoteSession]을 알리고 거부한다.
     * @return 연결된 세션이 있으면 true
     */
    fun checkUploadEntry(): Boolean {
        if (hasSession()) return true
        notices.report(NoticeMessage.NoRemoteSession)
        return false
    }

    private fun isSession(state: RemoteConnectionState): Boolean = state is RemoteConnectionState.Connected
}
