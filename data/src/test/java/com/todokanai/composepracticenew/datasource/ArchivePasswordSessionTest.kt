package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** [askingPasswordSession]이 묻는 쪽의 Job이 취소되면 답을 기다리지 않는지 검증하는 단위 테스트. */
class ArchivePasswordSessionTest {

    @Test
    fun `묻는 쪽의 Job이 취소되면 비밀번호를 기다리지 않고 취소로 끝난다`() {
        val job = Job()
        val asking = CountDownLatch(1)
        val askPassword = ArchivePasswordProvider { _, _ -> asking.countDown(); awaitCancellation() }
        val session = askingPasswordSession("a.zip", askPassword, job) {}
        var result: Result<String>? = null

        val call = thread { result = runCatching { session.verifiedPassword { PasswordCheck.ACCEPTED } } }
        assertTrue(asking.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS))
        job.cancel()
        call.join(TIMEOUT_MILLIS)

        assertFalse(call.isAlive)
        assertTrue(result?.exceptionOrNull() is CancellationException)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 1_000L
    }
}
