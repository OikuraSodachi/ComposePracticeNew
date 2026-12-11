package com.todokanai.composepracticenew.compose.listview

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [ListWithBottomButtons]가 목록에 넘기는 아래 여백이 겹친 버튼의 높이와 같은지 검증한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ListWithBottomButtonsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `버튼이 아무것도 그리지 않으면 목록 아래 여백은 0이다`() {
        assertEquals(0.dp, bottomPaddingWith {})
    }

    @Test
    fun `버튼 높이만큼 목록 아래 여백을 준다`() {
        assertEquals(48.dp, bottomPaddingWith { Box(Modifier.height(48.dp)) })
    }

    /** [buttons]를 겹쳐 그렸을 때 목록이 받은 아래 여백. */
    private fun bottomPaddingWith(buttons: @Composable () -> Unit): Dp {
        var received: PaddingValues? = null
        composeRule.setContent {
            ListWithBottomButtons(Modifier, buttons) { received = it }
        }
        composeRule.waitForIdle()
        return checkNotNull(received).calculateBottomPadding()
    }
}
