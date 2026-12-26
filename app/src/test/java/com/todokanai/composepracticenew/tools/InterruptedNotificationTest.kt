package com.todokanai.composepracticenew.tools

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.channelIdOf
import com.todokanai.composepracticenew.notification.factoryOf
import com.todokanai.composepracticenew.model.NotificationKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class InterruptedNotificationTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private val manager = application.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() = shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `답을 기다리는 알림은 확인 필요 채널에 띄운다`() {
        leaveOperationNotification()

        assertEquals(channelIdOf(NotificationKind.Alerting.NEEDS_ANSWER), shown().channelId)
    }

    @Test
    fun `설정을 읽기 전에 바꾼 중단 알림은 읽은 뒤 설정대로 다시 띄운다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)

        notifierOf(repo).interruptLeftoverProgress()

        assertEquals(channelIdOf(NotificationKind.Alerting.FINISHED), shown().channelId)
        assertEquals(Notification.VISIBILITY_SECRET, shown().visibility)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, shown().groupAlertBehavior)

        repo.load()

        assertEquals(Notification.VISIBILITY_PRIVATE, shown().visibility)
        assertEquals(Notification.GROUP_ALERT_ALL, shown().groupAlertBehavior)
    }

    @Test
    fun `설정을 읽기 전에 사용자가 지운 중단 알림은 다시 띄우지 않는다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)
        notifierOf(repo).interruptLeftoverProgress()
        manager.cancelAll()

        repo.load()

        assertEquals(0, manager.activeNotifications.size)
    }

    private fun leaveOperationNotification() =
        notifierOf(InMemoryNotificationSettings()).awaitingAnswerNotification(FileOperationType.COPY, QuestionKind.CONFLICT, 1)

    private fun notifierOf(repo: InMemoryNotificationSettings) =
        MyNotification(application, factoryOf(application, repo), NotificationPoster(application), CoroutineScope(Dispatchers.Unconfined))

    private fun shown(): Notification = manager.activeNotifications.single().notification
}
