package com.todokanai.composepracticenew.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [AppNoticeHost]를 화면 위에 겹쳐 두어도 터치가 아래 화면으로 가는지 검증한다.
 */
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
}
