package com.todokanai.composepracticenew.compose.dialog

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PortRangeTextTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `범위를 벗어난 포트를 입력하면 허용 범위를 숫자로 보인다`() {
        composeRule.setContent {
            AddRemoteStorageDialog(
                onConfirm = {},
                onDismiss = {},
                violations = { setOf(RemoteStorageInputError.PORT_OUT_OF_RANGE) }
            )
        }

        composeRule.onNode(hasSetTextAction() and hasText("21")).performTextReplacement("70000")

        composeRule.onNodeWithText("포트는 1~65535 사이의 숫자여야 합니다", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `저장된 포트가 잘못됐다는 알림은 허용 범위를 숫자로 보인다`() {
        composeRule.setContent {
            ConnectFailureNoticeDialog(kind = ConnectFailureDialog.InvalidPort, onDismiss = {})
        }

        composeRule.onNodeWithText(
            "저장된 서버 설정의 포트가 1~65535 범위를 벗어나 연결할 수 없습니다. 서버 설정을 편집해 포트를 고쳐 주세요."
        ).assertExists()
    }
}
