package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.repository.OperationNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FtpLateCancelResultTest {

    @get:Rule val folder = TemporaryFolder()

    private val client = FakeFtpClient().apply { streamContent = "data".toByteArray() }
    private val session = FtpSession(client, Dispatchers.IO)
    private val parts = FtpOperationParts(session, Dispatchers.IO)
    private val fixture = SessionManagerFixture()

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun `마지막 원격 파일을 지우는 중 취소하면 실패 항목을 담은 결과를 돌려준다`() {
        val result = deleteCancellingOn("/b.txt")

        assertTrue(result.toString(), result is IoResult.PartiallyFailed)
        assertEquals(listOf("a.txt"), (result as IoResult.PartiallyFailed).failures.map(FailedItem::path))
    }

    @Test
    fun `남은 원격 파일이 있을 때 취소하면 나머지를 지우지 않고 취소한다`() {
        assertNull(deleteCancellingOn("/a.txt"))
        assertEquals(listOf("/a.txt"), client.deleteRequests)
    }

    @Test
    fun `마지막 파일의 업로드 완료 응답을 받는 중 취소하면 업로드 결과를 돌려준다`() {
        val result = transferCancellingOnReply(2) {
            parts.uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(uploadOf("a.txt"), uploadOf("b.txt"))) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("/a.txt", "/b.txt"), client.storeRequests)
        assertEquals(emptyList<String>(), client.deleteRequests)
    }

    @Test
    fun `남은 업로드 파일이 있을 때 취소하면 다음 파일을 올리지 않고 취소한다`() {
        assertNull(transferCancellingOnReply(1) {
            parts.uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(uploadOf("a.txt"), uploadOf("b.txt"))) {}
        })
        assertEquals(listOf("/a.txt"), client.storeRequests)
    }

    @Test
    fun `마지막 파일의 다운로드 완료 응답을 받는 중 취소하면 다운로드 결과를 돌려준다`() {
        val result = transferCancellingOnReply(2) {
            parts.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(listOf(downloadOf("a.txt"), downloadOf("b.txt")), UnexpectedConflictResolver) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals("data", File(folder.root, "b.txt").readText())
    }

    @Test
    fun `남은 다운로드 파일이 있을 때 취소하면 다음 파일을 받지 않고 취소한다`() {
        assertNull(transferCancellingOnReply(1) {
            parts.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(listOf(downloadOf("a.txt"), downloadOf("b.txt")), UnexpectedConflictResolver) {}
        })
        assertEquals(listOf("/a.txt"), client.retrieveRequests)
    }

    @Test
    fun `작업이 결과를 내는 사이 취소하면 작업 결과를 돌려준다`() {
        assertEquals(IoResult.Done, operationCancelledBefore(IoResult.Done))
    }

    @Test
    fun `취소한 뒤 연결이 끊겨 작업이 멈추면 연결 실패가 아니라 취소로 끝낸다`() {
        assertNull(operationCancelledBefore(IoResult.ConnectionLost(FailureReason.ConnectionClosed)))
    }

    private fun operationCancelledBefore(outcome: IoResult<Unit>): IoResult<Unit>? {
        val token = RemoteSession(1, fixture.remoteServerOf(fixture.server()))
        return resultOrNullIfCancelled {
            val job = coroutineContext.job
            fixture.operationSessions.withOperationSession(token) {
                job.cancel()
                outcome
            }
        }
    }

    private fun transferCancellingOnReply(number: Int, transfer: suspend () -> IoResult<Unit>): IoResult<Unit>? {
        runBlocking { session.markLoggedIn(null) }
        return resultOrNullIfCancelled {
            val job = coroutineContext.job
            client.onCompletePending = { if (client.completePendingCalls == number) job.cancel(); true }
            transfer()
        }
    }

    private fun uploadOf(name: String) = UploadSource(File(folder.root, name).apply { writeText("data") }.path, FtpUri("ftp://host/$name"))

    private fun downloadOf(name: String) = DownloadSource(FtpUri("ftp://host/$name"), File(folder.root, name).path, false)

    private fun deleteCancellingOn(path: String): IoResult<Unit>? {
        runBlocking { session.markLoggedIn(null) }
        return resultOrNullIfCancelled {
            val job = coroutineContext.job
            client.onDeleteFile = { deleting -> if (deleting == path) job.cancel(); deleting != "/a.txt" }
            parts.deletion.delete(listOf(fileTarget("ftp://host/a.txt"), fileTarget("ftp://host/b.txt"))) {}
        }
    }

    private fun resultOrNullIfCancelled(operation: suspend CoroutineScope.() -> IoResult<Unit>): IoResult<Unit>? = runBlocking {
        var result: IoResult<Unit>? = null
        launch { result = operation() }.join()
        result
    }
}
