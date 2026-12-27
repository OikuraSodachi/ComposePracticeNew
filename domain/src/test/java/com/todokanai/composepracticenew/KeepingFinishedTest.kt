package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.operation.keepingFinished
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeepingFinishedTest {

    @Test
    fun `withContext 블록이 결과를 낸 뒤 취소가 확인돼도 결과를 돌려준다`() = runBlocking {
        var result: String? = null
        launch {
            val job = this
            result = keepingFinished { finish -> withContext(Dispatchers.IO) { job.cancel(); finish("done") } }
        }.join()

        assertEquals("done", result)
    }

    @Test
    fun `결과를 낸 뒤 자식 코루틴을 기다리는 동안 취소돼도 결과를 돌려준다`() = runBlocking {
        var result: String? = null
        launch {
            val job = this
            result = keepingFinished { finish ->
                coroutineScope {
                    launch { awaitCancellation() }
                    finish("done").also { job.cancel() }
                }
            }
        }.join()

        assertEquals("done", result)
    }

    @Test
    fun `결과를 내기 전에 취소되면 취소를 전파한다`() = runBlocking {
        var result: String? = null
        launch {
            val job = this
            result = keepingFinished { finish ->
                job.cancel()
                awaitCancellation()
                @Suppress("UNREACHABLE_CODE") finish("done")
            }
        }.join()

        assertNull(result)
    }
}
