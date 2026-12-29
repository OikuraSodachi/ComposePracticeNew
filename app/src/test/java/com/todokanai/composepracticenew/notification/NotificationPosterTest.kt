package com.todokanai.composepracticenew.notification

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import com.todokanai.composepracticenew.model.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NotificationPosterTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private val manager = application.getSystemService(NotificationManager::class.java)

    @Test
    fun `알림 권한이 있으면 알림을 띄운다`() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        post()

        assertEquals(listOf(ID), shownIds())
    }

    @Test
    fun `알림 권한이 없으면 알림을 띄우지 않는다`() {
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        post()

        assertEquals(emptyList<Int>(), shownIds())
    }

    private fun post() {
        val notification = factoryOf(application, InMemoryNotificationSettings())
            .builder(NotificationKind.Quiet.CONNECTION)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .build()
        NotificationPoster(application).postIfPermitted(tag = null, ID, notification)
    }

    private fun shownIds(): List<Int> = manager.activeNotifications.map { it.id }

    private companion object {
        const val ID = 1
    }
}
