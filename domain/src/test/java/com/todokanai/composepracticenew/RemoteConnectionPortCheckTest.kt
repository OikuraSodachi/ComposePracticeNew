package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteConnectionPortCheckTest {

    private val connection = FakeRemoteConnection()
    private val useCase = RemoteConnectionUseCase(connection, FakeRootNavigator(), RecordingConnectAttemptListener())

    @Test
    fun `포트가 범위를 벗어나면 연결을 시도하지 않고 포트 오류로 알린다`() {
        listOf(0, 65536, -1).forEach { port ->
            val result = runBlocking { useCase.connectAndNavigate(itemWithPort(port)) }

            assertEquals("port=$port", ConnectResult.Failed(ConnectFailureReason.INVALID_PORT), result)
        }
        assertEquals(emptyList<Int>(), connectedPorts())
    }

    @Test
    fun `포트가 범위 안이면 연결을 시도한다`() {
        listOf(1, 21, 65535).forEach { port -> runBlocking { useCase.connectAndNavigate(itemWithPort(port)) } }

        assertEquals(listOf(1, 21, 65535), connectedPorts())
    }

    private fun itemWithPort(port: Int) = RemoteStorageItem(name = "nas", address = "192.168.0.1", port = port, userId = "", password = "", settings = RemoteProtocolSettings.Ftp("UTF-8"))

    private fun connectedPorts(): List<Int> = connection.connected.map { it.port }
}
