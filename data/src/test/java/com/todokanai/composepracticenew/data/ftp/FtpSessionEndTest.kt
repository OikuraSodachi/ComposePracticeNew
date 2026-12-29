package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

class FtpSessionEndTest {

    private val client = FakeFtpClient()
    private val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }

    @Test
    fun `취소된 코루틴에서 상태 잠금이 경합 중이어도 세션을 끊김 상태로 바꾸고 소켓을 닫는다`() {
        val lockHeld = CountDownLatch(1)
        val release = CountDownLatch(1)
        client.onIsConnected = { lockHeld.countDown(); release.await() }
        val holder = thread { runBlocking { session.isReady() } }
        lockHeld.await()
        client.onIsConnected = {}

        runBlocking {
            val ending = launch(start = CoroutineStart.UNDISPATCHED) {
                currentCoroutineContext().job.cancel()
                session.endUnusableSession()
            }
            release.countDown()
            ending.join()
        }
        holder.join()

        assertEquals(1, client.disconnectCalls)
        assertFalse(runBlocking { session.isReady() })
    }
}
