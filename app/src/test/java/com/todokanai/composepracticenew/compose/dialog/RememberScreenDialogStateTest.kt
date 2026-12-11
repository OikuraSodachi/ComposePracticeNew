package com.todokanai.composepracticenew.compose.dialog

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [rememberScreenDialogState]가 화면이 컴포지션을 떠날 때 다이얼로그를 닫되, 구성 변경으로 다시 만들어질 때는 닫지 않는지 검증한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RememberScreenDialogStateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val state = CountingDialogState()

    @Test
    fun `화면이 컴포지션을 떠나면 다이얼로그를 닫는다`() {
        var shown by mutableStateOf(true)
        composeRule.setContent { if (shown) rememberScreenDialogState(state) }

        shown = false
        composeRule.waitForIdle()

        assertEquals(1, state.dismissCount)
    }

    @Test
    fun `구성 변경으로 다시 만들어지면 다이얼로그를 닫지 않는다`() {
        composeRule.setContent { rememberScreenDialogState(state) }

        composeRule.activityRule.scenario.recreate()

        assertEquals(0, state.dismissCount)
    }

    /** [dismissAll] 호출을 세는 다이얼로그 상태. */
    private class CountingDialogState : ScreenDialogState() {
        var dismissCount = 0

        override fun dismissAll() {
            dismissCount++
        }
    }
}
