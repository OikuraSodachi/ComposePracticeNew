package com.todokanai.composepracticenew.compose.settings

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.NotificationChoice
import com.todokanai.composepracticenew.ui.model.NotificationChoices
import com.todokanai.composepracticenew.ui.model.NotificationKindStatus
import com.todokanai.composepracticenew.ui.model.NotificationSettingsUiState
import com.todokanai.composepracticenew.ui.model.SoundSetting
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NotificationSettingsSectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()

    @Test
    fun `스위치를 누르면 그 종류의 바뀔 값을 넘긴다`() {
        val kind = NotificationKind.Alerting.FINISHED
        show(
            NotificationKindStatus(kind, SystemDelivery.ALLOWED, isHiddenOnLockScreenBySystem = false),
            NotificationChoice(SoundSetting(kind, isEnabled = true), isShownOnLockScreen = false)
        )

        composeRule.onNodeWithText(text(R.string.notification_sound)).performClick()
        composeRule.onNodeWithText(text(R.string.notification_lock_screen)).performClick()
        composeRule.onNodeWithText(text(R.string.notification_open_system_settings)).performClick()

        assertEquals(listOf("sound FINISHED false", "lock FINISHED true", "open FINISHED"), calls)
    }

    @Test
    fun `항상 무음인 종류에는 소리 항목이 없고 시스템에서 꺼진 것을 알린다`() {
        show(
            NotificationKindStatus(NotificationKind.Quiet.PROGRESS, SystemDelivery.BLOCKED, isHiddenOnLockScreenBySystem = false),
            NotificationChoice(sound = null, isShownOnLockScreen = true)
        )

        composeRule.onNodeWithText(text(R.string.notification_sound)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.notification_kind_blocked)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.notification_kind_hidden_on_lock_screen)).assertDoesNotExist()
    }

    @Test
    fun `시스템에서 잠금화면 표시를 끈 종류는 앱 설정이 켜져 있어도 숨겨진다고 알린다`() {
        show(
            NotificationKindStatus(NotificationKind.Quiet.PROGRESS, SystemDelivery.ALLOWED, isHiddenOnLockScreenBySystem = true),
            NotificationChoice(sound = null, isShownOnLockScreen = true)
        )

        composeRule.onNodeWithText(text(R.string.notification_kind_hidden_on_lock_screen)).assertIsDisplayed()
    }

    @Test
    fun `설정을 읽지 못하면 스위치 대신 읽지 못했다고 알리고 시스템 설정은 열 수 있다`() {
        show(NotificationKindStatus(NotificationKind.Alerting.FINISHED, SystemDelivery.ALLOWED, isHiddenOnLockScreenBySystem = false), choice = null)

        composeRule.onNodeWithText(text(R.string.notification_settings_unreadable)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.notification_sound)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.notification_lock_screen)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.notification_open_system_settings)).performClick()
        assertEquals(listOf("open FINISHED"), calls)
    }

    private fun show(status: NotificationKindStatus, choice: NotificationChoice?) = composeRule.setContent {
        NotificationSettingsSection(
            state = NotificationSettingsUiState(isAppBlocked = false, kinds = listOf(status), choices = choice?.let { NotificationChoices.Loaded(mapOf(status.kind to it)) } ?: NotificationChoices.Unreadable),
            onSoundChange = { kind, enabled -> calls += "sound $kind $enabled" },
            onLockScreenChange = { kind, shown -> calls += "lock $kind $shown" },
            onOpenAppSettings = { calls += "open app" },
            onOpenKindSettings = { calls += "open $it" }
        )
    }

    private fun text(id: Int): String = RuntimeEnvironment.getApplication().getString(id)
}
