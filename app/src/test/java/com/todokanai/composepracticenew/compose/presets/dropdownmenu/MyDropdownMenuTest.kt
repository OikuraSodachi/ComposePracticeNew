package com.todokanai.composepracticenew.compose.presets.dropdownmenu

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [MyDropdownMenu]가 항목을 눌러도 메뉴를 닫지 않고 그 항목의 동작만 실행하는지 검증한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MyDropdownMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `항목을 눌러도 메뉴는 열린 채 그 항목의 동작만 실행한다`() {
        val expanded = mutableStateOf(true)
        val clicked = mutableListOf<String>()
        composeRule.setContent {
            MyDropdownMenu(contents = listOf(DropdownItem("a") { clicked += "a" }, DropdownItem("b") { clicked += "b" }), expanded = expanded)
        }

        composeRule.onNodeWithText("a").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("a"), clicked)
        assertTrue(expanded.value)
    }
}
