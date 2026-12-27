package com.todokanai.composepracticenew.service

import android.app.Application
import android.app.Notification
import com.todokanai.composepracticenew.MutableProgressRepository
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.OperationNotificationStatus
import com.todokanai.composepracticenew.notification.channelIdOf
import com.todokanai.composepracticenew.notification.factoryOf
import com.todokanai.composepracticenew.notification.iconResOf
import com.todokanai.composepracticenew.usecase.ProgressUseCase
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FileOperationServiceNotificationTest {

    private val application: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `서비스 알림은 작업 진행 종류의 채널과 잠금화면 설정을 따른다`() {
        val repo = InMemoryNotificationSettings()
        repo.saveLockScreen(NotificationKind.Quiet.PROGRESS, false)

        val shown = foregroundNotificationWith(repo)

        assertEquals(channelIdOf(NotificationKind.Quiet.PROGRESS), shown.channelId)
        assertEquals(Notification.VISIBILITY_SECRET, shown.visibility)
    }

    @Test
    fun `서비스 알림은 진행 중 아이콘을 쓴다`() {
        val shown = foregroundNotificationWith(InMemoryNotificationSettings())

        assertEquals(iconResOf(OperationNotificationStatus.IN_PROGRESS), shown.smallIcon.resId)
    }

    private fun foregroundNotificationWith(repo: InMemoryNotificationSettings): Notification {
        val service = Robolectric.buildService(FileOperationForegroundService::class.java).get()
        service.notifications = factoryOf(application, repo)
        service.poster = NotificationPoster(application)
        service.policy = FileOperationServicePolicy(ProgressUseCase(MutableProgressRepository()))
        service.protection = FileOperationProtection(AcceptingController)
        service.onStartCommand(null, 0, 1)
        return shadowOf(service).lastForegroundNotification
    }

    private object AcceptingController : FileOperationServiceController {
        override fun start(requestId: Int) = true
    }
}
