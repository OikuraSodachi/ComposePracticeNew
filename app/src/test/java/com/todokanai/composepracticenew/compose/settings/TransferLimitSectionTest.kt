package com.todokanai.composepracticenew.compose.settings

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.todokanai.composepracticenew.InMemoryTransferLimits
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.usecase.TransferLimitUseCase
import com.todokanai.composepracticenew.viewmodel.TransferLimitViewModel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TransferLimitSectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val repo = InMemoryTransferLimits()

    @Before
    fun setUp() {
        val viewModel = TransferLimitViewModel(TransferLimitUseCase(repo))
        composeRule.setContent {
            val state by viewModel.uiState.collectAsState()
            state?.let { TransferLimitSection(it, viewModel::onLimitChange) }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `고른 상한은 그 방향에만 저장되고 고른 값으로 보인다`() {
        composeRule.onNodeWithText(text(R.string.transfer_limit_upload)).performClick()
        option("256 kB/s").performClick()

        option("256 kB/s").assertIsSelected()
        assertEquals(StoredTransferLimits.Loaded(TransferLimits(upload = TransferRateLimit.BytesPerSecond(256 * 1024))), repo.limits.value)
    }

    @Test
    fun `설정을 읽지 못하면 고를 수 없고 읽지 못했다고 알린다`() {
        repo.failToRead()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.transfer_limit_unreadable)).assertExists()
        composeRule.onNodeWithText(text(R.string.transfer_limit_upload)).assertDoesNotExist()
    }

    private fun option(label: String) = composeRule.onNode(hasText(label) and isSelectable())

    private fun text(id: Int): String = RuntimeEnvironment.getApplication().getString(id)
}
