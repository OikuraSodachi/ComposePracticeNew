package com.todokanai.composepracticenew

import android.content.Intent
import com.todokanai.composepracticenew.compose.activity.isNewLaunchIntent
import com.todokanai.composepracticenew.myobjects.OperationConstants.NOTIFICATION_LAUNCH_FLAGS
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewLaunchIntentTest {

    @Test
    fun `Activity가 없을 때 알림을 눌러 처음 실행하면 처리한다`() {
        assertTrue(isNewLaunchIntent(hasSavedState = false, intentFlags = NOTIFICATION_LAUNCH_FLAGS))
    }

    @Test
    fun `회전이나 프로세스 복원으로 다시 만들어지면 처리하지 않는다`() {
        assertFalse(isNewLaunchIntent(hasSavedState = true, intentFlags = NOTIFICATION_LAUNCH_FLAGS))
    }

    @Test
    fun `최근 앱에서 다시 실행하면 처리하지 않는다`() {
        val fromHistory = NOTIFICATION_LAUNCH_FLAGS or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY

        assertFalse(isNewLaunchIntent(hasSavedState = false, intentFlags = fromHistory))
    }
}
