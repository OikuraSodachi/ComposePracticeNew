package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.data.ftp.ScriptedFtpServer.Companion.TIMEOUT_MILLIS
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.Socket
import java.net.SocketException
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class FtpTransferStalledTransferTest {

    private val dir: File = Files.createTempDirectory("ftp-stalled-transfer-test").toFile()
    private val client = SessionFtpClient().apply { sendDataSocketBufferSize = SMALL_BUFFER }
    private val session = FtpSession(client, Dispatchers.IO, ioTimeoutMillis = IO_TIMEOUT_MILLIS)
    private var server: ScriptedFtpServer? = null

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
        server?.close()
        dir.deleteRecursively()
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `다운로드 중 서버가 데이터를 보내지 않으면 읽기 상한에 그 파일만 실패하고 데이터 연결을 리셋한다`() {
        val serverEnd = AtomicReference<DataEnd>()
        connect("RETR" to { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Opening data connection")
                serverEnd.set(readToEnd(socket))
            }
            exchange.send("426 Transfer aborted")
        })

        val result = runBlocking { FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(sources = listOf(DownloadSource(FtpUri("ftp://host/a.bin"), File(dir, "a.bin").path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.TransferFailed("Read timed out", "426 Transfer aborted")), result)
        assertEquals(DataEnd.RESET, serverEnd.get())
        assertTrue(runBlocking { session.isReady() })
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `업로드 중 서버가 받기를 멈추면 쓰기 상한에 그 파일만 실패하고 서버는 파일 끝이 아니라 연결 리셋을 받는다`() {
        val localFile = File(dir, "a.bin").apply { writeBytes(ByteArray(STALL_BYTES)) }
        val serverEnd = AtomicReference<DataEnd>()
        connect("STOR" to { exchange ->
            exchange.data.receiveBufferSize = SMALL_BUFFER
            exchange.data.accept().use { socket ->
                exchange.send("150 Ok to send data")
                Thread.sleep(IO_TIMEOUT_MILLIS * 4L)
                serverEnd.set(readToEnd(socket))
            }
            exchange.send("426 Transfer aborted")
        })

        val result = runBlocking { FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(UploadSource(localFile.path, FtpUri("ftp://host/a.bin")))) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.TransferFailed("Write timed out", "426 Transfer aborted")), result)
        assertEquals(DataEnd.RESET, serverEnd.get())
        assertTrue(runBlocking { session.isReady() })
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `업로드를 전송 도중 실패로 멈추면 서버는 파일 끝이 아니라 연결 리셋을 받는다`() {
        val localFile = File(dir, "a.bin").apply { writeBytes(ByteArray(STALL_BYTES)) }
        val serverEnd = AtomicReference<DataEnd>()
        connect("STOR" to { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Ok to send data")
                serverEnd.set(readToEnd(socket))
            }
            exchange.send("426 Transfer aborted")
        })

        val result = runBlocking {
            FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(UploadSource(localFile.path, FtpUri("ftp://host/a.bin"))), FailingWhileSending).singleItemResult()
        }

        assertEquals(IoResult.ItemFailed(FailureReason.TransferFailed(LOCAL_FAILURE)), result)
        assertEquals(DataEnd.RESET, serverEnd.get())
        assertTrue(runBlocking { session.isReady() })
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `업로드를 끝까지 보내면 서버는 연결 리셋이 아니라 파일 끝을 받는다`() {
        val localFile = File(dir, "a.bin").apply { writeBytes(ByteArray(SMALL_BUFFER)) }
        val serverEnd = AtomicReference<DataEnd>()
        connect("STOR" to { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Ok to send data")
                serverEnd.set(readToEnd(socket))
            }
            exchange.send("226 Transfer complete")
        })

        val result = runBlocking { FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(UploadSource(localFile.path, FtpUri("ftp://host/a.bin")))) {}.singleItemResult() }

        assertEquals(IoResult.Done, result)
        assertEquals(DataEnd.EOF, serverEnd.get())
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `업로드 중 취소되면 서버는 파일 끝이 아니라 연결 리셋을 받는다`() {
        val localFile = File(dir, "a.bin").apply { writeBytes(ByteArray(STALL_BYTES)) }
        val serverEnd = CompletableFuture<DataEnd>()
        connect("STOR" to { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Ok to send data")
                serverEnd.complete(readToEnd(socket))
            }
            exchange.send("426 Transfer aborted")
        })

        assertThrows(CancellationException::class.java) {
            runBlocking { FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(UploadSource(localFile.path, FtpUri("ftp://host/a.bin")))) { throw CancellationException("취소") } }
        }

        assertEquals(DataEnd.RESET, serverEnd.get(TIMEOUT_MILLIS.toLong(), TimeUnit.MILLISECONDS))
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `데이터가 상한보다 짧은 간격으로 계속 오면 전체 시간이 상한을 넘어도 받는다`() {
        val chunks = listOf("aa", "bb", "cc", "dd")
        connect("RETR" to { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Opening data connection")
                chunks.forEach { chunk ->
                    Thread.sleep(IO_TIMEOUT_MILLIS / 2L)
                    socket.getOutputStream().apply { write(chunk.toByteArray()); flush() }
                }
            }
            exchange.send("226 Transfer complete")
        })
        val localFile = File(dir, "a.bin")

        val result = runBlocking { FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(sources = listOf(DownloadSource(FtpUri("ftp://host/a.bin"), localFile.path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.Done, result)
        assertEquals(chunks.joinToString(""), localFile.readText())
    }

    private fun readToEnd(socket: Socket): DataEnd = try {
        val input = socket.getInputStream()
        val buffer = ByteArray(SMALL_BUFFER)
        while (input.read(buffer) != -1) Unit
        DataEnd.EOF
    } catch (_: SocketException) {
        DataEnd.RESET
    }

    private enum class DataEnd {
        EOF,
        RESET
    }

    private fun connect(handler: Pair<String, (ScriptedFtpServer.Exchange) -> Unit>) {
        val scripted = ScriptedFtpServer(mapOf(handler)).also { server = it }
        client.connect(scripted.host, scripted.port)
        client.soTimeout = TIMEOUT_MILLIS
        client.enterLocalPassiveMode()
        runBlocking { session.markLoggedIn(home = null) }
    }

    private object FailingWhileSending : ProgressListener {
        override fun invoke(phase: ProgressPhase) = throw LocalEndException(IOException(LOCAL_FAILURE))

        override fun afterItem(phase: ProgressPhase) = Unit
    }

    private companion object {
        const val IO_TIMEOUT_MILLIS = 300
        const val SMALL_BUFFER = 4 * 1024
        const val STALL_BYTES = 16 * 1024 * 1024
        const val LOCAL_FAILURE = "local read failed"
        const val TEST_TIMEOUT_MILLIS = 15_000L
    }
}
