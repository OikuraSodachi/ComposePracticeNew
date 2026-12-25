package com.todokanai.composepracticenew

import android.app.Application
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.ui.model.failureTextOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FailureTextResolutionTest {

    @Test
    fun `읽지 못한 목록 줄과 보통 경로가 섞인 알림은 줄이 끝나는 곳을 괄호로 닫는다`() {
        val failure = IoResult.PartiallyFailed(
            listOf(
                FailedItem("r", FailureReason.UnreadableListingEntry("type=file;size=abc; a, b.txt")),
                FailedItem("r/c.txt", FailureReason.IoFailed("권한 없음"))
            )
        )

        val text = failureTextOf(failure, OperationKind.Tracked(FileOperationType.DOWNLOAD))?.resolve(RuntimeEnvironment.getApplication())

        assertEquals(
            "다운로드 실패: 2개 항목 — 목록 항목을 읽지 못했습니다 1개, 그 밖의 원인 1종 1개 " +
                "(r (서버가 보낸 줄: type=file;size=abc; a, b.txt), r/c.txt)",
            text
        )
    }
}
