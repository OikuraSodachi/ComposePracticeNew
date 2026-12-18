package com.todokanai.composepracticenew.data.ftp

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

class WriteBoundedSocketTest {

    private val server = ServerSocket().apply {
        receiveBufferSize = SMALL_BUFFER
        bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
    }
    private val socket = WriteBoundedSocket(WRITE_TIMEOUT_MILLIS).apply { sendBufferSize = SMALL_BUFFER }

    @After
    fun tearDown() {
        runCatching { socket.close() }
        server.close()
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `받는 쪽이 읽지 않아 쓰기가 막히면 제한 시간에 끝내고 소켓을 닫는다`() {
        val peer = connect()

        peer.use {
            assertThrows(SocketTimeoutException::class.java) { writeRepeatedly(STALL_BYTES) }
        }

        assertTrue(socket.isClosed)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `제한 시간에 닫으면 받는 쪽은 파일 끝이 아니라 연결 리셋을 받는다`() {
        val peer = connect()

        peer.use {
            assertThrows(SocketTimeoutException::class.java) { writeRepeatedly(STALL_BYTES) }
            assertThrows(SocketException::class.java) { readToEnd(it) }
        }
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `제한 시간에 닫힌 뒤의 쓰기도 제한 시간 초과로 알린다`() {
        val peer = connect()
        val output = socket.getOutputStream()

        peer.use {
            assertThrows(SocketTimeoutException::class.java) { writeRepeatedly(STALL_BYTES) }
            assertThrows(SocketTimeoutException::class.java) { output.write(ByteArray(1)) }
        }
    }

    @Test
    fun `받는 쪽이 계속 읽으면 제한 시간보다 오래 걸리는 전송도 끊지 않는다`() {
        val peer = connect()
        val reader = thread { peer.use { it.getInputStream().readBytes() } }

        repeat(SLOW_WRITE_COUNT) {
            socket.getOutputStream().write(ByteArray(SMALL_BUFFER))
            Thread.sleep(WRITE_TIMEOUT_MILLIS / 4)
        }
        socket.shutdownOutput()
        reader.join(JOIN_TIMEOUT_MILLIS)

        assertFalse(socket.isClosed)
    }

    private fun connect(): Socket {
        socket.connect(server.localSocketAddress)
        return server.accept()
    }

    private fun writeRepeatedly(total: Int) {
        val chunk = ByteArray(CHUNK_BYTES)
        repeat(total / CHUNK_BYTES) { socket.getOutputStream().write(chunk) }
    }

    private fun readToEnd(peer: Socket) {
        val buffer = ByteArray(CHUNK_BYTES)
        val input = peer.getInputStream()
        while (input.read(buffer) != -1) Unit
    }

    private companion object {
        const val WRITE_TIMEOUT_MILLIS = 300L
        const val SMALL_BUFFER = 4 * 1024
        const val CHUNK_BYTES = 64 * 1024
        const val STALL_BYTES = 64 * 1024 * 1024
        const val SLOW_WRITE_COUNT = 8
        const val JOIN_TIMEOUT_MILLIS = 5_000L
        const val TEST_TIMEOUT_MILLIS = 10_000L
    }
}
