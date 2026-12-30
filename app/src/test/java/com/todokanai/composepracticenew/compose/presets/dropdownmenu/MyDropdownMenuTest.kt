package com.todokanai.composepracticenew.compose.presets.dropdownmenu

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MyDropdownMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `항목을 눌러도 메뉴는 닫기를 요청하지 않고 그 항목의 동작만 실행한다`() {
        var dismissRequests = 0
        val clicked = mutableListOf<String>()
        composeRule.setContent {
            MyDropdownMenu(
                contents = listOf(DropdownItem("a") { clicked += "a" }, DropdownItem("b") { clicked += "b" }),
                expanded = true,
                onDismissRequest = { dismissRequests++ }
            )
        }

        composeRule.onNodeWithText("a").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("a"), clicked)
        assertEquals(0, dismissRequests)
    }
}
