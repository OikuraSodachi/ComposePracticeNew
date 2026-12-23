package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteRootNavigationTest {

    private val nas = RemoteStorageItem(id = 5L, name = "nas", address = "192.168.0.1", port = 21, userId = "", password = "", settings = RemoteProtocolSettings.Ftp("UTF-8"))

    @Test
    fun `연결에 성공하면 연결한 서버의 루트로 이동한다`() {
        val rootNavigator = FakeRootNavigator()

        val result = runBlocking { RemoteConnectionUseCase(FakeRemoteConnection(), rootNavigator, RecordingConnectAttemptListener()).connectAndNavigate(nas) }

        assertEquals(ConnectResult.Connected, result)
        assertEquals(listOf(nas), rootNavigator.navigated)
    }

    @Test
    fun `연결에 실패하면 이동하지 않는다`() {
        val rootNavigator = FakeRootNavigator()
        val failed = ConnectResult.Failed(ConnectFailureReason.CONNECTION_FAILED)

        runBlocking { RemoteConnectionUseCase(FakeRemoteConnection(failed), rootNavigator, RecordingConnectAttemptListener()).connectAndNavigate(nas) }

        assertEquals(emptyList<RemoteStorageItem>(), rootNavigator.navigated)
    }
}
