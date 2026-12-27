package com.todokanai.composepracticenew.compose.frag

import android.app.Application
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.InMemoryTransferLimits
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.SystemNotificationStatus
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import com.todokanai.composepracticenew.usecase.TransferLimitUseCase
import com.todokanai.composepracticenew.viewmodel.NotificationSettingsViewModel
import com.todokanai.composepracticenew.viewmodel.TransferLimitViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OpenSystemSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val application: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `활성인 설정 화면에서 누르면 시스템 설정을 연다`() {
        show(Lifecycle.State.RESUMED)

        clickAppSettings()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(application).nextStartedActivity.action)

        clickKindSettings()
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, shadowOf(application).nextStartedActivity.action)
    }

    @Test
    fun `떠나는 중인 설정 화면에서 누른 것은 버린다`() {
        show(Lifecycle.State.STARTED)

        clickAppSettings()
        clickKindSettings()

        assertNull(shadowOf(application).nextStartedActivity)
    }

    private fun show(state: Lifecycle.State) {
        val viewModel = NotificationSettingsViewModel(
            NotificationSettingsUseCase(InMemoryNotificationSettings(), RecordingOperationNotices()),
            AppBlockedStatus
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides FixedLifecycleOwner(state)) {
                SettingsFrag(Modifier, viewModel, TransferLimitViewModel(TransferLimitUseCase(InMemoryTransferLimits())))
            }
        }
        composeRule.waitForIdle()
    }

    private fun clickAppSettings() =
        composeRule.onNodeWithText(application.getString(R.string.notification_open_app_settings)).performClick()

    private fun clickKindSettings() =
        composeRule.onAllNodesWithText(application.getString(R.string.notification_open_system_settings)).onFirst().performClick()

    private class FixedLifecycleOwner(state: Lifecycle.State) : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = state }
    }

    private object AppBlockedStatus : SystemNotificationStatus {
        override fun isAppBlocked() = true

        override fun deliveryOf(kind: NotificationKind) = SystemDelivery.ALLOWED

        override fun isHiddenOnLockScreen(kind: NotificationKind) = false
    }
}
