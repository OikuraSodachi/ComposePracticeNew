package com.todokanai.composepracticenew

import android.app.Application
import android.content.Intent
import com.todokanai.composepracticenew.compose.activity.ProgressDialogRequest
import com.todokanai.composepracticenew.compose.activity.progressDialogRequestOf
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.notificationids.NotificationProcessToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [progressDialogRequestOf]가 진행 알림 intent의 extra에서 작업을 꺼내는지 검증한다. 꺼낸 값의 판정은 [ProgressDialogRequestTest]가 맡는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProgressDialogRequestIntentTest {

    @Test
    fun `진행 알림 intent이면 extra에 담긴 작업을 돌려준다`() {
        val intent = Intent()
            .putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
            .putExtra(EXTRA_ACTION_KEY, 3)
            .putExtra(EXTRA_INSTANCE_ID, 7)

        assertEquals(ProgressDialogRequest(operationTypeId = 3, instanceId = 7), progressDialogRequestOf(intent))
    }

    @Test
    fun `extra가 없는 intent나 intent가 없으면 null이다`() {
        assertNull(progressDialogRequestOf(Intent()))
        assertNull(progressDialogRequestOf(null))
    }
}
