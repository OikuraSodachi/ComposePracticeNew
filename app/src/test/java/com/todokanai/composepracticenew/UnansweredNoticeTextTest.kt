package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.noticeTextOf
import org.junit.Assert.assertEquals
import org.junit.Test

class UnansweredNoticeTextTest {

    @Test
    fun `압축 파일에 추가하다 답이 없어 멈추면 압축 파일이 바뀌지 않았다고 알린다`() {
        QuestionKind.entries.forEach { kind ->
            assertEquals(UiText.Resource(R.string.notice_remainder_archive_unchanged), unansweredRemainderOf(FileOperationType.ARCHIVE_ADD, kind))
        }
    }

    @Test
    fun `압축 파일 안에서 이동하다 답이 없어 멈추면 압축 파일이 바뀌지 않았다고 알린다`() {
        assertEquals(
            UiText.Resource(R.string.notice_remainder_archive_unchanged),
            unansweredRemainderOf(FileOperationType.ARCHIVE_MOVE, QuestionKind.CONFLICT)
        )
    }

    @Test
    fun `답이 없어 멈춘 작업이 알리는 남은 결과는 취소했을 때와 같다`() {
        FileOperationType.entries.forEach { type ->
            assertEquals(cancelledRemainderOf(type), unansweredRemainderOf(type, QuestionKind.CONFLICT))
        }
    }

    private fun unansweredRemainderOf(type: FileOperationType, kind: QuestionKind): Any =
        argsOf(NoticeMessage.UnansweredQuestion(type, kind, "a.zip", 6)).last()

    private fun cancelledRemainderOf(type: FileOperationType): Any = argsOf(NoticeMessage.Cancelled(OperationKind.Tracked(type))).last()

    private fun argsOf(message: NoticeMessage): List<Any> = (noticeTextOf(message) as UiText.Resource).args
}
