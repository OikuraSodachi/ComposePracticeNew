package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.compose.activity.MISSING_EXTRA
import com.todokanai.composepracticenew.compose.activity.ProgressDialogRequest
import com.todokanai.composepracticenew.compose.activity.progressDialogRequestOf
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.notificationids.NotificationProcessToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressDialogRequestTest {

    private val thisProcess = NotificationProcessToken.value

    @Test
    fun `이 프로세스가 만든 intent이면 담긴 작업을 돌려준다`() {
        assertEquals(
            ProgressDialogRequest(operationType = FileOperationType.COPY, instanceId = 7),
            progressDialogRequestOf(processToken = thisProcess, operationType = FileOperationType.COPY, instanceId = 7)
        )
    }

    @Test
    fun `다른 프로세스가 만든 intent는 무시한다`() {
        assertNull(progressDialogRequestOf(processToken = "other-process", operationType = FileOperationType.COPY, instanceId = 7))
    }

    @Test
    fun `프로세스 값이 없는 intent는 무시한다`() {
        assertNull(progressDialogRequestOf(processToken = null, operationType = FileOperationType.COPY, instanceId = 7))
    }

    @Test
    fun `작업 종류나 인스턴스 ID가 빠지면 무시한다`() {
        assertNull(progressDialogRequestOf(processToken = thisProcess, operationType = null, instanceId = 7))
        assertNull(progressDialogRequestOf(processToken = thisProcess, operationType = FileOperationType.COPY, instanceId = MISSING_EXTRA))
    }
}
