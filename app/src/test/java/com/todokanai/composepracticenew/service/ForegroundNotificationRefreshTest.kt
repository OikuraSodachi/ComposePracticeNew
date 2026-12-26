package com.todokanai.composepracticenew.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.factoryOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ForegroundNotificationRefreshTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private val manager = application.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() = shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `떠 있는 서비스 알림은 잠금화면 설정이 바뀌면 다시 그린다`() {
        val repo = InMemoryNotificationSettings()
        start(repo)
        assertEquals(Notification.VISIBILITY_PRIVATE, shownVisibility())

        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)
        shadowOf(application.mainLooper).idle()

        assertEquals(Notification.VISIBILITY_SECRET, shownVisibility())
    }

    @Test
    fun `잠금화면 설정을 바꿨다가 되돌리면 되돌린 표시로 바로 다시 그린다`() {
        val repo = InMemoryNotificationSettings()
        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)
        start(repo)
        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, true)
        shadowOf(application.mainLooper).idle()
        assertEquals(Notification.VISIBILITY_PRIVATE, shownVisibility())

        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)
        shadowOf(application.mainLooper).idle()

        assertEquals(Notification.VISIBILITY_SECRET, shownVisibility())
    }

    @Test
    fun `설정을 읽기 전에 띄운 서비스 알림은 읽은 뒤 설정대로 다시 그린다`() {
        val repo = InMemoryNotificationSettings(isLoaded = false)
        start(repo)
        assertEquals(Notification.VISIBILITY_SECRET, shownVisibility())

        repo.load()
        shadowOf(application.mainLooper).idle()

        assertEquals(Notification.VISIBILITY_PRIVATE, shownVisibility())
    }

    @Test
    fun `시스템이 갱신을 버려 이전 표시로 남은 서비스 알림은 다시 띄운다`() {
        val repo = InMemoryNotificationSettings()
        start(repo)
        val beforeChange = manager.activeNotifications.single { it.id == ProbeService.ID }.notification
        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)
        shadowOf(application.mainLooper).idle()
        manager.notify(ProbeService.ID, beforeChange)

        shadowOf(application.mainLooper).idleFor(1, TimeUnit.SECONDS)

        assertEquals(Notification.VISIBILITY_SECRET, shownVisibility())
    }

    @Test
    fun `멈춘 뒤에는 설정이 바뀌어도 알림을 다시 띄우지 않는다`() {
        val repo = InMemoryNotificationSettings()
        val service = start(repo)
        service.stop.complete(Unit)
        shadowOf(application.mainLooper).idle()
        manager.cancelAll()

        repo.saveLockScreen(NotificationKind.Quiet.CONNECTION, false)
        shadowOf(application.mainLooper).idle()

        assertEquals(0, manager.activeNotifications.size)
    }

    private fun start(repo: InMemoryNotificationSettings): ProbeService {
        val service = Robolectric.buildService(ProbeService::class.java).get()
        service.notifications = factoryOf(application, repo)
        service.poster = NotificationPoster(application)
        service.onStartCommand(null, 0, 1)
        shadowOf(application.mainLooper).idle()
        return service
    }

    private fun shownVisibility(): Int = manager.activeNotifications.single { it.id == ProbeService.ID }.notification.visibility
}

class ProbeService : SelfStoppingForegroundService() {
    val stop = CompletableDeferred<Unit>()

    override val notificationId = ID
    override val foregroundStartType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC

    override fun foregroundNotificationOf(intent: Intent?): Notification =
        notifications.builder(NotificationKind.Quiet.CONNECTION).setSmallIcon(android.R.drawable.stat_sys_upload).build()

    override suspend fun awaitStop() = stop.await()

    override fun onStartRefused(intent: Intent?) = error("거부되지 않는다")

    companion object {
        const val ID = 77
    }
}
