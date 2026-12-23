package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectAttemptDiscardsFailuresTest {

    private val attemptListener = RecordingConnectAttemptListener()

    @Test
    fun `연결 시도를 시작하면 이전 실패를 빼게 한다`() {
        runBlocking { useCaseAnswering(ConnectResult.Connected).connectAndNavigate(itemWithPort(21)) }

        assertEquals(1, attemptListener.startedCount)
    }

    @Test
    fun `실패한 연결 시도도 시작할 때 이전 실패를 빼게 한다`() {
        runBlocking { useCaseAnswering(ConnectResult.Failed(ConnectFailureReason.CONNECTION_FAILED)).connectAndNavigate(itemWithPort(21)) }

        assertEquals(1, attemptListener.startedCount)
    }

    @Test
    fun `포트 오류로 접속하지 않는 시도도 시작할 때 이전 실패를 빼게 한다`() {
        runBlocking { useCaseAnswering(ConnectResult.Connected).connectAndNavigate(itemWithPort(0)) }

        assertEquals(1, attemptListener.startedCount)
    }

    private fun useCaseAnswering(result: ConnectResult) =
        RemoteConnectionUseCase(FakeRemoteConnection(result), FakeRootNavigator(), attemptListener)

    private fun itemWithPort(port: Int) = RemoteStorageItem(name = "nas", address = "192.168.0.1", port = port, userId = "", password = "", settings = RemoteProtocolSettings.Ftp("UTF-8"))
}
