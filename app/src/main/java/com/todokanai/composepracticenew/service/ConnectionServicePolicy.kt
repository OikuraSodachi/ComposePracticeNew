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

    /**
     * 연결 유지 서비스가 보호를 줄 수 없게 됐을 때([ConnectionProtectionLoss]), 연결을 끊김([RemoteConnectionState.Lost])으로 종료한다.
     * 사용자가 요청한 종료가 아니므로 화면은 끊긴 세션과 같이 다룬다(원격 화면을 나가고 전송 대기 상태를 버린다).
     * 연결된 세션이 없으면(연결 작업 중·이미 끊김·종료됨) 아무것도 끝내지 않는다. 연결 작업 중인 세션은 연결되면 서비스를 시작하므로, 그때 시작이 거부되면 다시 이 종료를 받는다.
     * @return 연결된 세션을 끝냈으면 true
     */
    suspend fun endProtection(): Boolean = connectionDropUseCase.drop()
}
