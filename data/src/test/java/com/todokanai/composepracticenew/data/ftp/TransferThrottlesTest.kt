package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferThrottlesTest {

    private val stored = MutableSharedFlow<StoredTransferLimits>(replay = 1)

    @Test
    fun `상한은 그 방향의 전송에만 걸린다`() = runTest {
        val throttles = throttles()
        emit(StoredTransferLimits.Loaded(TransferLimits(upload = LIMITED)))

        assertEquals(TransferThrottle.LIMITED_CHUNK_SIZE, throttles.upload.chunkSize())
        assertEquals(TRANSFER_BUFFER_SIZE, throttles.download.chunkSize())
    }

    @Test
    fun `설정을 읽지 못하게 되면 마지막으로 읽은 상한을 쓴다`() = runTest {
        val throttles = throttles()
        emit(StoredTransferLimits.Loaded(TransferLimits(download = LIMITED)))
        emit(StoredTransferLimits.Unreadable)

        assertEquals(TransferThrottle.LIMITED_CHUNK_SIZE, throttles.download.chunkSize())

        emit(StoredTransferLimits.Loaded(TransferLimits()))

        assertEquals(TRANSFER_BUFFER_SIZE, throttles.download.chunkSize())
    }

    @Test
    fun `설정을 읽은 적이 없이 읽지 못하면 제한하지 않는다`() = runTest {
        val throttles = throttles()
        emit(StoredTransferLimits.Unreadable)

        assertEquals(TRANSFER_BUFFER_SIZE, throttles.upload.chunkSize())
    }

    @Test
    fun `설정을 처음 읽을 때까지 전송을 시작하지 않는다`() = runTest {
        val throttles = throttles()
        val size = async { throttles.upload.chunkSize() }
        runCurrent()
        assertFalse(size.isCompleted)

        emit(StoredTransferLimits.Loaded(TransferLimits(upload = LIMITED)))

        assertEquals(TransferThrottle.LIMITED_CHUNK_SIZE, size.await())
    }

    private fun TestScope.emit(value: StoredTransferLimits) {
        check(stored.tryEmit(value))
        runCurrent()
    }

    private fun TestScope.throttles(): TransferThrottles {
        val repo = object : TransferLimitRepository {
            override val limits = stored
            override fun save(direction: TransferDirection, limit: TransferRateLimit) = error("저장하지 않는다")
        }
        return TransferThrottles(repo, backgroundScope).also { runCurrent() }
    }

    private companion object {
        val LIMITED = TransferRateLimit.BytesPerSecond(1024)
    }
}
