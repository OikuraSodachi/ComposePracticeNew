package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.usecase.OperationNoticeUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OperationNoticesTest {

    private val notices = OperationNotices()

    @Test
    fun `받는 화면이 없을 때 넣은 메시지는 나중에 받기 시작하면 넣은 순서대로 알린다`() = runTest {
        notices.report(msg("복사 실패"))
        notices.report(completed(FileOperationType.DELETE))

        val shown = mutableListOf<NoticeMessage>()
        backgroundScope.launch { OperationNoticeUseCase(notices).deliver { shown += it.message } }
        runCurrent()

        assertEquals(listOf(msg("복사 실패"), completed(FileOperationType.DELETE)), shown)
        assertEquals(emptyList<Any>(), notices.pending.value)
    }

    @Test
    fun `여러 곳이 함께 받아도 각 메시지는 한 곳에서만 알린다`() = runTest {
        val first = mutableListOf<NoticeMessage>()
        val second = mutableListOf<NoticeMessage>()
        backgroundScope.launch { OperationNoticeUseCase(notices).deliver { first += it.message } }
        backgroundScope.launch { OperationNoticeUseCase(notices).deliver { second += it.message } }
        runCurrent()

        notices.report(msg("이동 실패"))
        notices.report(completed(FileOperationType.COPY))
        runCurrent()

        assertEquals(setOf(completed(FileOperationType.COPY), msg("이동 실패")), (first + second).toSet())
        assertEquals(2, (first + second).size)
        assertEquals(emptyList<Any>(), notices.pending.value)
    }

    @Test
    fun `앞 메시지를 다 보여 주기 전에는 다음 메시지를 꺼내지 않는다`() = runTest {
        repeat(6) { notices.report(msg("전송 실패 $it")) }
        val shown = mutableListOf<NoticeMessage>()
        val dismissed = Channel<Unit>()
        backgroundScope.launch {
            OperationNoticeUseCase(notices).deliver {
                shown += it.message
                dismissed.receive()
            }
        }
        runCurrent()

        assertEquals(listOf(msg("전송 실패 0")), shown)
        assertEquals((1..5).map { msg("전송 실패 $it") }, notices.pending.value.map { it.content.message })

        repeat(6) {
            dismissed.send(Unit)
            runCurrent()
        }

        assertEquals((0..5).map { msg("전송 실패 $it") }, shown)
        assertEquals(emptyList<Any>(), notices.pending.value)
    }

    @Test
    fun `보여 주는 도중 취소되면 그 메시지를 넣은 순서 자리로 돌려놓는다`() = runTest {
        notices.report(msg("압축 실패"))
        notices.report(completed(FileOperationType.MOVE))
        val receiving = backgroundScope.launch { OperationNoticeUseCase(notices).deliver { Channel<Unit>().receive() } }
        runCurrent()

        receiving.cancel()
        runCurrent()

        assertEquals(listOf(msg("압축 실패"), completed(FileOperationType.MOVE)), notices.pending.value.map { it.content.message })
    }

    @Test
    fun `꺼낸 메시지는 다시 꺼낼 수 없다`() {
        notices.report(msg("압축 실패"))
        val id = notices.pending.value.single().id

        assertTrue(notices.claim(id))
        assertFalse(notices.claim(id))
    }

    private fun msg(text: String) = NoticeMessage.OperationFailed(OperationKind.Instant(InstantOperation.MAKE_FOLDER, "new"), IoResult.ItemFailed(FailureReason.IoFailed(text)))

    private fun completed(type: FileOperationType) = NoticeMessage.Completed(OperationKind.Tracked(type))
}
