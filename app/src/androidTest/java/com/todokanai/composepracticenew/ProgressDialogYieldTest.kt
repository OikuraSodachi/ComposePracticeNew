package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.ByteAmountModel
import com.todokanai.composepracticenew.ui.model.ProgressPhaseModel
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.compose.presets.dialog.LocalOpenDialogRegistry
import com.todokanai.composepracticenew.compose.presets.dialog.OpenDialogRegistry
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.ui.model.ProgressStateModel
import com.todokanai.composepracticenew.ui.model.ShownProgress
import com.todokanai.composepracticenew.navigation.ProgressSection
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressDialogYieldTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val shownProgress = MutableStateFlow<ShownProgress?>(
        ShownProgress(
            instanceId = 1,
            progress = ProgressStateModel(FileOperationType.UPLOAD, ProgressPhaseModel.Bytes(ByteAmountModel.Known(30, "100 B"), "30 B", 1, 1, null))
        )
    )

    private val progressTitle get() = composeRule.activity.getString(R.string.progress_dialog_title)

    private val otherDialogTitle = "other dialog"

    private var showOtherDialog by mutableStateOf(false)

    @Test
    fun 다른_다이얼로그가_없으면_진행률_다이얼로그를_표시한다() {
        setContent()

        composeRule.onNodeWithText(progressTitle).assertExists()
    }

    @Test
    fun 다른_다이얼로그가_뜨면_진행률_다이얼로그를_숨기고_닫히면_다시_표시한다() {
        setContent()
        composeRule.onNodeWithText(progressTitle).assertExists()

        showOtherDialog = true
        composeRule.waitForIdle()

        composeRule.onNodeWithText(otherDialogTitle).assertExists()
        composeRule.onNodeWithText(progressTitle).assertDoesNotExist()

        showOtherDialog = false
        composeRule.waitForIdle()

        composeRule.onNodeWithText(progressTitle).assertExists()
    }

    @Test
    fun 두_다이얼로그가_처음부터_함께_만들어져도_진행률_다이얼로그를_숨긴다() {
        showOtherDialog = true
        setContent()

        composeRule.onNodeWithText(otherDialogTitle).assertExists()
        composeRule.onNodeWithText(progressTitle).assertDoesNotExist()
    }

    private fun setContent() {
        composeRule.setContent {
            val registry = remember { OpenDialogRegistry() }
            CompositionLocalProvider(LocalOpenDialogRegistry provides registry) {
                if (showOtherDialog) {
                    AppAlertDialog(
                        onDismissRequest = {},
                        confirmButton = {},
                        title = { Text(otherDialogTitle) }
                    )
                }
            }
            ProgressSection(
                shownProgress = shownProgress,
                openDialogRegistry = registry,
                onDismiss = {},
                onCancel = {}
            )
        }
    }
}
