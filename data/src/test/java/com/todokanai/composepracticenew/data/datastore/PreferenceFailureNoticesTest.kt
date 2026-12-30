package com.todokanai.composepracticenew.data.datastore

import java.io.IOException
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.usecase.PreferenceFailureUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PreferenceFailureNoticesTest {

    private val notices = PreferenceFailureNotices { _, _ -> }

    @Test
    fun `여러 곳이 함께 받아도 각 실패는 한 곳에서만 알린다`() = runTest {
        val first = mutableListOf<PreferenceFailure>()
        val second = mutableListOf<PreferenceFailure>()
        backgroundScope.launch { PreferenceFailureUseCase(notices).deliver { first += it } }
        backgroundScope.launch { PreferenceFailureUseCase(notices).deliver { second += it } }
        runCurrent()

        notices.report(PreferenceFailure.SAVE, IOException())
        notices.report(PreferenceFailure.RESET, IOException())
        runCurrent()

        assertEquals(listOf(PreferenceFailure.SAVE, PreferenceFailure.RESET), (first + second).sorted())
        assertEquals(emptyList<Any>(), notices.pending.value)
    }

    @Test
    fun `꺼낸 알림은 다시 꺼낼 수 없다`() {
        notices.report(PreferenceFailure.SAVE, IOException())
        val id = notices.pending.value.single().id

        assertTrue(notices.claim(id))
        assertFalse(notices.claim(id))
    }

    @Test
    fun `읽기가 회복하면 알리지 않은 읽기 실패만 빠진다`() {
        notices.report(PreferenceFailure.READ, IOException())
        notices.report(PreferenceFailure.SAVE, IOException())

        notices.readRecovered()

        assertEquals(listOf(PreferenceFailure.SAVE), notices.pending.value.map { it.content })
    }

    @Test
    fun `보여 주는 도중 읽기가 회복한 읽기 실패는 취소돼도 돌려놓지 않는다`() = runTest {
        notices.report(PreferenceFailure.READ, IOException())
        notices.report(PreferenceFailure.SAVE, IOException())
        val receiving = backgroundScope.launch { PreferenceFailureUseCase(notices).deliver { Channel<Unit>().receive() } }
        runCurrent()

        notices.readRecovered()
        receiving.cancel()
        runCurrent()

        assertEquals(listOf(PreferenceFailure.SAVE), notices.pending.value.map { it.content })
    }

    @Test
    fun `보여 주는 도중 읽기가 회복하면 그 읽기 실패의 표시를 거두고 다음 실패를 알린다`() = runTest {
        val shown = mutableListOf<PreferenceFailure>()
        notices.report(PreferenceFailure.READ, IOException())
        notices.report(PreferenceFailure.SAVE, IOException())
        backgroundScope.launch {
            PreferenceFailureUseCase(notices).deliver {
                if (it == PreferenceFailure.READ) awaitCancellation()
                shown += it
            }
        }
        runCurrent()

        notices.readRecovered()
        runCurrent()

        assertEquals(listOf(PreferenceFailure.SAVE), shown)
        assertTrue(notices.pending.value.isEmpty())
    }
}
