package com.todokanai.composepracticenew.notification

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.activity.ComponentActivity
import com.todokanai.composepracticenew.model.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SystemNotificationSettingsTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).get()

    @Before
    fun setUp() = shadowOf(application).checkActivities(true)

    @Test
    fun `종류의 채널 설정 화면을 연다`() {
        addScreen(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)

        assertTrue(activity.openNotificationSettingsOf(NotificationKind.Alerting.NEEDS_ANSWER))

        val started = shadowOf(application).nextStartedActivity
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, started.action)
        assertEquals(application.packageName, started.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertEquals(channelIdOf(NotificationKind.Alerting.NEEDS_ANSWER), started.getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    @Test
    fun `채널 설정 화면이 없으면 앱 알림 설정 화면을 연다`() {
        addScreen(Settings.ACTION_APP_NOTIFICATION_SETTINGS)

        assertTrue(activity.openNotificationSettingsOf(NotificationKind.Quiet.PROGRESS))

        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(application).nextStartedActivity.action)
    }

    @Test
    fun `열 수 있는 화면이 없으면 열지 못했다고 돌려준다`() {
        assertFalse(activity.openNotificationSettingsOf(NotificationKind.Quiet.PROGRESS))
        assertFalse(activity.openAppNotificationSettings())
    }

    private fun addScreen(action: String) {
        val screen = ComponentName("com.android.settings", action)
        shadowOf(application.packageManager).run {
            addActivityIfNotPresent(screen)
            addIntentFilterForActivity(screen, IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }
}
