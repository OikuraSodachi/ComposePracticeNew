package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator

class RemoteConnectionUseCase(
    private val connection: RemoteConnectionRepository,
    private val rootNavigator: RemoteRootNavigator,
    private val failureAlerts: ConnectFailureAlertReporter
) {
    /**
     * 원격 스토리지에 연결하고, 연결되면 루트 경로로 이동한다.
     * 포트가 범위를 벗어난 접속 정보는 연결을 시도하지 않고 [ConnectFailureReason.INVALID_PORT]로 알린다.
     * 시작할 때 아직 알리지 않은 이전 시도의 실패를 알림함([failureAlerts])에서 뺀다 — 이 시도가 성공한 뒤 이전 실패가 보여 이 연결이 실패한 것처럼 보이지 않도록.
     * @return 연결 결과. 실패하면 이동하지 않는다
     */
    suspend fun connectAndNavigate(item: RemoteStorageItem): ConnectResult {
        failureAlerts.connectionStarted()
        if (item.port !in RemoteStorageItem.PORT_RANGE) return ConnectResult.Failed(ConnectFailureReason.INVALID_PORT)
        val result = connection.connect(item)
        if (result == ConnectResult.Connected) rootNavigator.navigateToRoot(item)
        return result
    }
}
