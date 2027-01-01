package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.repository.FtpRepositoryImpl
import com.todokanai.composepracticenew.repository.OperationNotices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class FtpThrottledTransferTest {

    private val dir: File = Files.createTempDirectory("ftp-throttled-test").toFile()
    private val fixture = SessionManagerFixture()
    private val content = Random(1).nextBytes(TransferThrottle.LIMITED_CHUNK_SIZE * 5 + 7)
    @Volatile private var uploaded: ByteArray? = null
    private val server = fixture.server(
        mapOf(
            "MLST" to { it.send("500 Unknown command") },
            "DELE" to { it.send("250 Deleted") },
            "STOR" to { exchange ->
                exchange.data.accept().use { socket ->
                    exchange.send("150 Ok to send data")
                    uploaded = runCatching { socket.getInputStream().readBytes() }.getOrNull()
                }
                exchange.send("226 Transfer complete")
            },
            "RETR" to { exchange ->
                exchange.data.accept().use { socket ->
                    exchange.send("150 Opening data connection")
                    socket.getOutputStream().write(content)
                }
                exchange.send("226 Transfer complete")
            },
        )
    )
    private val session: RemoteSession by lazy {
        assertEquals(ConnectResult.Connected, fixture.connect(server))
        fixture.manager.current()!!
    }

    @After
    fun tearDown() {
        fixture.close()
        dir.deleteRecursively()
    }

    @Test
    fun `제한해 받은 파일은 원본과 같고 상한만큼 걸린다`() {
        val repo = repoLimitedTo(CONTENT_IN_HALF_SECOND)
        val started = System.nanoTime()

        val result = runBlocking { repo.download(session, listOf(item("ftp://host/a.bin")), dir.path, UnexpectedConflictResolver, onProgress = {}) }

        assertEquals(IoResult.Done, result)
        assertArrayEquals(content, File(dir, "a.bin").readBytes())
        assertTrue(elapsedMillisSince(started) >= 400)
    }

    @Test
    fun `제한해 올린 파일은 원본과 같고 상한만큼 걸린다`() {
        val repo = repoLimitedTo(CONTENT_IN_HALF_SECOND)
        val started = System.nanoTime()

        val result = runBlocking { repo.upload(session, listOf(localItem()), "ftp://host/dir", onProgress = {}) }

        assertEquals(IoResult.Done, result)
        assertArrayEquals(content, uploaded)
        assertTrue(elapsedMillisSince(started) >= 400)
    }

    @Test
    fun `차례를 기다리는 업로드를 취소하면 서버의 파일을 지우고 끝난다`() {
        val repo = repoLimitedTo(bytesPerSecond = 1)

        runBlocking {
            val upload = launch(Dispatchers.IO) { repo.upload(session, listOf(localItem()), "ftp://host/dir", onProgress = {}) }
            awaitUntil("업로드를 시작하지") { "STOR" in server.received }
            upload.cancelAndJoin()
        }

        awaitUntil("남은 파일을 지우지") { "DELE" in server.received }
    }

    private fun repoLimitedTo(bytesPerSecond: Long): FtpRepositoryImpl {
        val limited = { TransferThrottle { TransferRateLimit.BytesPerSecond(bytesPerSecond) } }
        return FtpRepositoryImpl(fixture.manager, fixture.operationSessions, OperationNotices(), UnexpectedLeftoverDiscarder, TransferThrottles(upload = limited(), download = limited()))
    }

    private fun localItem(): FileHolderItem = item(File(dir, "a.bin").apply { writeBytes(content) }.path)

    private fun item(path: String) = FileHolderItem(path = path, name = "a.bin", isDirectory = false, sizeBytes = null, lastModifiedMillis = 0L)

    private fun elapsedMillisSince(started: Long) = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)

    private companion object {
        const val CONTENT_IN_HALF_SECOND = TransferThrottle.LIMITED_CHUNK_SIZE * 10L
    }
}
