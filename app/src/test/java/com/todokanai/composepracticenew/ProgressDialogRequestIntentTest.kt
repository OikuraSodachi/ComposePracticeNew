package com.todokanai.composepracticenew

import android.app.Application
import android.content.Intent
import com.todokanai.composepracticenew.compose.activity.ProgressDialogRequest
import com.todokanai.composepracticenew.compose.activity.progressDialogRequestOf
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.composepracticenew.notification.intentId
import com.todokanai.notificationids.NotificationProcessToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProgressDialogRequestIntentTest {

    @Test
    fun `진행 알림 intent이면 extra에 담긴 작업을 돌려준다`() {
        val intent = Intent()
            .putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
            .putExtra(EXTRA_ACTION_KEY, FileOperationType.UPLOAD.intentId)
            .putExtra(EXTRA_INSTANCE_ID, 7)

        assertEquals(ProgressDialogRequest(operationType = FileOperationType.UPLOAD, instanceId = 7), progressDialogRequestOf(intent))
    }

    @Test
    fun `작업 종류 번호가 모르는 값이면 null이다`() {
        val intent = Intent()
            .putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
            .putExtra(EXTRA_ACTION_KEY, FileOperationType.entries.maxOf { it.intentId } + 1)
            .putExtra(EXTRA_INSTANCE_ID, 7)

        assertNull(progressDialogRequestOf(intent))
    }

    @Test
    fun `인스턴스 ID가 없거나 정수가 아니면 null이다`() {
        val withoutInstanceId = Intent()
            .putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
            .putExtra(EXTRA_ACTION_KEY, FileOperationType.UPLOAD.intentId)

        assertNull(progressDialogRequestOf(withoutInstanceId))
        assertNull(progressDialogRequestOf(Intent(withoutInstanceId).putExtra(EXTRA_INSTANCE_ID, "7")))
    }

    @Test
    fun `extra가 없는 intent나 intent가 없으면 null이다`() {
        assertNull(progressDialogRequestOf(Intent()))
        assertNull(progressDialogRequestOf(null))
    }
}
