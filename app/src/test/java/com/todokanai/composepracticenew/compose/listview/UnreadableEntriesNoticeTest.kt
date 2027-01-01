package com.todokanai.composepracticenew.compose.listview

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.ui.model.ListingKey
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.viewmodel.ListingDialogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UnreadableEntriesNoticeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val dialogState = ListingDialogState()
    private val unreadable = listOf(FailureReason.UnreadableListingEntry("줄1"), FailureReason.DuplicatedListingEntry("줄2"))
    private var listing by mutableStateOf<ListingUiState>(loaded(unreadable))

    @Test
    fun `읽지 못한 항목 안내를 누르면 항목마다 원인과 받은 줄을 보인다`() {
        show()
        composeRule.onNodeWithText(noticeOf(2)).assertHasClickAction().performClick()

        composeRule.onNodeWithText(text(R.string.failure_with_received_line, text(R.string.failure_unreadable_listing_entry), "줄1")).assertExists()
        composeRule.onNodeWithText(text(R.string.failure_with_received_line, text(R.string.failure_duplicated_listing_entry), "줄2")).assertExists()
    }

    @Test
    fun `읽지 못한 항목 안내의 터치 높이는 48dp 이상이다`() {
        show()

        val touchHeightPx = composeRule.onNodeWithText(noticeOf(2)).fetchSemanticsNode().touchBoundsInRoot.height

        assertTrue(touchHeightPx / composeRule.density.density >= 48f)
    }

    @Test
    fun `확인을 누르면 닫힌다`() {
        show()
        composeRule.onNodeWithText(noticeOf(2)).performClick()

        composeRule.onNodeWithText(text(R.string.btn_confirm)).performClick()

        composeRule.onNodeWithText(text(R.string.failure_with_received_line, text(R.string.failure_unreadable_listing_entry), "줄1")).assertDoesNotExist()
        assertNull(dialogState.unreadableEntries)
    }

    @Test
    fun `열린 동안 목록이 바뀌어도 누른 순간의 원인을 보인다`() {
        show()
        composeRule.onNodeWithText(noticeOf(2)).performClick()

        listing = loaded(emptyList())
        composeRule.waitForIdle()

        assertEquals(unreadable, dialogState.unreadableEntries)
        composeRule.onNodeWithText(text(R.string.failure_with_received_line, text(R.string.failure_unreadable_listing_entry), "줄1")).assertExists()
    }

    @Test
    fun `읽지 못한 항목이 없으면 안내를 보이지 않는다`() {
        listing = loaded(emptyList())
        show()

        composeRule.onNodeWithText(noticeOf(0)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.empty_directory)).assertExists()
    }

    private fun show() = composeRule.setContent {
        DirectoryListingContent(modifier = Modifier, listing = listing, onRetry = {}, dialogState = dialogState) {}
    }

    private fun noticeOf(count: Int) = text(R.string.listing_partially_unreadable, count)

    private fun text(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun loaded(unreadable: List<FailureReason>) =
        ListingUiState.Loaded(items = emptyList(), key = ListingKey(path = "ftp://h/a", generation = 1), unreadable = unreadable)
}
