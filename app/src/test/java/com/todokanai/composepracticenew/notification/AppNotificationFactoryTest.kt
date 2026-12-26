package com.todokanai.composepracticenew.notification

import android.app.Application
import android.app.Notification
import androidx.core.app.NotificationCompat
import com.todokanai.composepracticenew.model.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppNotificationFactoryTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `기본값이면 완료와 확인 필요만 소리를 내고 모두 잠금화면에 보인다`() {
        val factory = factoryOf(context, InMemoryNotificationSettings())

        assertEquals(
            listOf<NotificationKind>(NotificationKind.Alerting.FINISHED, NotificationKind.Alerting.NEEDS_ANSWER),
            NotificationKind.all.filterNot { factory.isSilent(it) }
        )
        NotificationKind.all.forEach { assertEquals(NotificationCompat.VISIBILITY_PRIVATE, factory.build(it).visibility) }
    }

    @Test
    fun `끈 종류만 소리가 없고 숨긴 종류만 잠금화면에서 빠진다`() {
        val repo = InMemoryNotificationSettings()
        val factory = factoryOf(context, repo)

        repo.saveSound(NotificationKind.Alerting.FINISHED, false)
        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)

        assertEquals(true, factory.isSilent(NotificationKind.Alerting.FINISHED))
        assertEquals(false, factory.isSilent(NotificationKind.Alerting.NEEDS_ANSWER))
        assertEquals(
            listOf<NotificationKind>(NotificationKind.Quiet.CONNECTION),
            NotificationKind.all.filter { factory.build(it).visibility == NotificationCompat.VISIBILITY_SECRET }
        )
    }

    @Test
    fun `설정을 읽기 전에는 모든 종류가 소리 없이 잠금화면에서 빠진다`() {
        val factory = factoryOf(context, InMemoryNotificationSettings(isLoaded = false))

        NotificationKind.all.forEach {
            assertEquals(true, factory.isSilent(it))
            assertEquals(NotificationCompat.VISIBILITY_SECRET, factory.build(it).visibility)
        }
    }

    @Test
    fun `설정을 읽지 못하는 동안에는 모든 종류가 소리 없이 잠금화면에서 빠진다`() {
        val repo = InMemoryNotificationSettings()
        val factory = factoryOf(context, repo)

        repo.failToRead()

        NotificationKind.all.forEach {
            assertEquals(true, factory.isSilent(it))
            assertEquals(NotificationCompat.VISIBILITY_SECRET, factory.build(it).visibility)
        }
    }

    @Test
    fun `알림은 그 종류의 채널에 담긴다`() {
        val factory = factoryOf(context, InMemoryNotificationSettings())

        NotificationKind.all.forEach { assertEquals(channelIdOf(it), factory.build(it).channelId) }
        assertEquals(NotificationKind.all.size, NotificationKind.all.map(::channelIdOf).distinct().size)
    }

    private fun AppNotificationFactory.build(kind: NotificationKind): Notification =
        builder(kind).setSmallIcon(android.R.drawable.stat_sys_upload).build()

    private fun AppNotificationFactory.isSilent(kind: NotificationKind): Boolean =
        build(kind).groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY
}
