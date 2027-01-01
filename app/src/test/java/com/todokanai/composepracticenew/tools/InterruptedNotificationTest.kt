package com.todokanai.composepracticenew.tools

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.notification.AppNotificationFactory
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.OperationNotificationStatus
import com.todokanai.composepracticenew.notification.channelIdOf
import com.todokanai.composepracticenew.notification.factoryOf
import com.todokanai.composepracticenew.notification.iconResOf
import com.todokanai.composepracticenew.notification.operationFactoryOf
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
    fun `남은 진행 알림은 설정을 읽은 뒤 설정대로 중단 알림으로 바꾼다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)

        interruptionOf(repo).interruptLeftoverProgress()

        assertEquals(channelIdOf(NotificationKind.Alerting.NEEDS_ANSWER), shown().channelId)

        repo.load()

        assertEquals(channelIdOf(NotificationKind.Alerting.FINISHED), shown().channelId)
        assertEquals(Notification.VISIBILITY_PRIVATE, shown().visibility)
        assertEquals(Notification.GROUP_ALERT_ALL, shown().groupAlertBehavior)
    }

    @Test
    fun `중단 알림은 중단 아이콘을 쓴다`() {
        leaveOperationNotification()

        interruptionOf(InMemoryNotificationSettings()).interruptLeftoverProgress()

        assertEquals(iconResOf(OperationNotificationStatus.INTERRUPTED), shown().smallIcon.resId)
    }

    @Test
    fun `설정을 읽지 못하면 남은 진행 알림을 소리 없이 숨긴 중단 알림으로 바로 바꾼다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)
        interruptionOf(repo).interruptLeftoverProgress()

        repo.failToRead()

        assertEquals(channelIdOf(NotificationKind.Alerting.FINISHED), shown().channelId)
        assertEquals(Notification.VISIBILITY_SECRET, shown().visibility)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, shown().groupAlertBehavior)
    }

    @Test
    fun `설정을 읽기 전에 사용자가 지운 진행 알림은 중단 알림으로 바꾸지 않는다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)
        interruptionOf(repo).interruptLeftoverProgress()
        manager.cancelAll()

        repo.load()

        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun `설정을 읽기 전에 시작한 새 작업의 알림은 중단으로 바꾸지 않는다`() {
        leaveOperationNotification()
        val repo = InMemoryNotificationSettings(isLoaded = false)
        val notifications = factoryOf(application, repo)
        interruptionOf(notifications).interruptLeftoverProgress()
        notifierOf(notifications).awaitingAnswerNotification(FileOperationType.COPY, QuestionKind.CONFLICT, 1)

        repo.load()

        assertEquals(
            setOf(channelIdOf(NotificationKind.Alerting.FINISHED), channelIdOf(NotificationKind.Alerting.NEEDS_ANSWER)),
            manager.activeNotifications.map { it.notification.channelId }.toSet()
        )
        assertEquals(2, manager.activeNotifications.size)
    }

    private fun leaveOperationNotification() =
        notifierOf(factoryOf(application, InMemoryNotificationSettings())).awaitingAnswerNotification(FileOperationType.COPY, QuestionKind.CONFLICT, 1)

    private fun notifierOf(notifications: AppNotificationFactory) =
        MyNotification(application, operationFactoryOf(application, notifications), NotificationPoster(application))

    private fun interruptionOf(repo: InMemoryNotificationSettings) = interruptionOf(factoryOf(application, repo))

    private fun interruptionOf(notifications: AppNotificationFactory) = LeftoverProgressInterruption(
        application, notifications, operationFactoryOf(application, notifications), NotificationPoster(application), CoroutineScope(Dispatchers.Unconfined)
    )

    private fun shown(): Notification = manager.activeNotifications.single().notification
}
