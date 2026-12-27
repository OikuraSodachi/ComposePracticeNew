package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FtpLateCancelResultTest {

    private val client = FakeFtpClient()
    private val session = FtpSession(client)
    private val parts = FtpOperationParts(session)
    private val fixture = SessionManagerFixture(keepAliveIntervalMillis = 50)
    private val release = CountDownLatch(1)

    @After
    fun tearDown() {
        release.countDown()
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
    fun `작업이 끝난 뒤 연결 유지 응답을 기다리는 동안 취소하면 작업 결과를 돌려준다`() {
        val server = fixture.server(mapOf("NOOP" to { release.await(ScriptedFtpServer.TIMEOUT_MILLIS.toLong(), TimeUnit.MILLISECONDS); it.send("200 NOOP ok") }))
        val token = RemoteSession(1, fixture.itemOf(server))

        val result = resultOrNullIfCancelled {
            val job = coroutineContext.job
            fixture.manager.withOperationSession(token) {
                while ("NOOP" !in server.received) delay(5)
                CoroutineScope(Dispatchers.IO).launch {
                    delay(100)
                    job.cancel()
                    release.countDown()
                }
                IoResult.Done
            }
        }

        assertEquals(IoResult.Done, result)
    }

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
