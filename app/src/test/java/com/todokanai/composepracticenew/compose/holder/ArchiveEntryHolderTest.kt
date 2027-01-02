package com.todokanai.composepracticenew.compose.holder

import android.app.Application
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ArchiveEntryHolderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val encrypted = RuntimeEnvironment.getApplication().getString(R.string.archive_entry_encrypted)

    @Test
    fun `수정 시각을 모르는 암호화 항목은 표시 문구만 보인다`() {
        show(lastModified = null)

        composeRule.onNodeWithText(encrypted, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `수정 시각을 아는 암호화 항목은 표시 문구와 수정 시각을 함께 보인다`() {
        show(lastModified = "어제")

        composeRule.onNodeWithText("$encrypted · 어제", useUnmergedTree = true).assertIsDisplayed()
    }

    private fun show(lastModified: String?) {
        val row = ArchiveEntryRow("a.txt", ArchiveEntryRowKind.ENCRYPTED_FILE, size = null, lastModified = lastModified, key = ArchiveEntryKey.Item(0))
        composeRule.setContent {
            ArchiveEntryHolder(
                modifier = Modifier,
                row = row,
                isSelected = false,
                clickEnabled = true,
                typeIcons = mapOf(row.fileType to ColorPainter(Color.Gray)),
                onClick = {}
            )
        }
    }
}
