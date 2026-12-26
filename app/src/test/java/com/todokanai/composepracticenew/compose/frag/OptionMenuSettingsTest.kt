package com.todokanai.composepracticenew.compose.frag

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.todokanai.composepracticenew.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OptionMenuSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `more 버튼의 메뉴에서 설정을 누르면 설정을 연다`() {
        var opened = 0
        composeRule.setContent {
            OptionTopBar(
                navigateToStorage = {},
                onNewFolderClick = null,
                onSortClick = {},
                onSettingsClick = { opened++ },
                onExit = {},
                onSearchClick = null
            )
        }

        composeRule.onNodeWithText(text(R.string.btn_more)).performClick()
        composeRule.onNodeWithText(text(R.string.btn_settings)).performClick()

        assertEquals(1, opened)
    }

    private fun text(id: Int): String = RuntimeEnvironment.getApplication().getString(id)
}
