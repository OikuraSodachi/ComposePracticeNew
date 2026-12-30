package com.todokanai.composepracticenew.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.AppNotice
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppNoticeHostTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `알림 호스트 아래 화면의 버튼을 누를 수 있다`() {
        var clicks = 0
        composeRule.setContent {
            Box {
                Button(onClick = { clicks++ }) { Text("under") }
                AppNoticeHost { awaitCancellation() }
            }
        }

        composeRule.onNodeWithText("under").performClick()
        composeRule.waitForIdle()

        assertEquals(1, clicks)
    }

    @Test
    fun `알림을 꺼내는 함수가 바뀌면 새 함수가 준 알림을 보인다`() {
        var showNotices by mutableStateOf<suspend (suspend (AppNotice) -> Unit) -> Nothing>({ awaitCancellation() })
        composeRule.setContent { AppNoticeHost(showNotices) }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            showNotices = { show ->
                show(AppNotice.ConnectionLost)
                awaitCancellation()
            }
        }

        composeRule.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.notice_connection_lost)).assertExists()
    }
}
