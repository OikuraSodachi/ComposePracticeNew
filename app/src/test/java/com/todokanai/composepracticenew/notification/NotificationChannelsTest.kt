package com.todokanai.composepracticenew.notification

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NotificationChannelsTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test
    fun `처음 설치하면 소리를 낼 수 있는 종류는 기본 중요도, 나머지는 낮은 중요도로 만든다`() {
        NotificationChannels(context).createAll()

        NotificationKind.Alerting.entries.forEach { assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(it)) }
        NotificationKind.Quiet.entries.forEach { assertEquals(NotificationManager.IMPORTANCE_LOW, importanceOf(it)) }
    }

    @Test
    fun `사용자가 끄거나 낮춘 채널에서 나뉜 채널은 그 중요도를 이어받는다`() {
        addChannel(NotificationKind.Alerting.FINISHED, NotificationManager.IMPORTANCE_LOW)
        addChannel(NotificationKind.Quiet.CONNECTION, NotificationManager.IMPORTANCE_NONE)

        NotificationChannels(context).createAll()

        assertEquals(NotificationManager.IMPORTANCE_LOW, importanceOf(NotificationKind.Alerting.NEEDS_ANSWER))
        assertEquals(NotificationManager.IMPORTANCE_NONE, importanceOf(NotificationKind.Alerting.CONNECTION_LOST))
    }

    @Test
    fun `바꾸지 않은 채널에서 나뉜 채널은 자기 기본 중요도로 만든다`() {
        addChannel(NotificationKind.Alerting.FINISHED, NotificationManager.IMPORTANCE_DEFAULT)
        addChannel(NotificationKind.Quiet.CONNECTION, NotificationManager.IMPORTANCE_LOW)

        NotificationChannels(context).createAll()

        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(NotificationKind.Alerting.NEEDS_ANSWER))
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(NotificationKind.Alerting.CONNECTION_LOST))
    }

    @Test
    fun `시스템에서 끄거나 무음으로 둔 종류를 가려낸다`() {
        addChannel(NotificationKind.Alerting.FINISHED, NotificationManager.IMPORTANCE_LOW)
        addChannel(NotificationKind.Alerting.NEEDS_ANSWER, NotificationManager.IMPORTANCE_DEFAULT)
        addChannel(NotificationKind.Quiet.PROGRESS, NotificationManager.IMPORTANCE_NONE)
        addChannel(NotificationKind.Quiet.CONNECTION, NotificationManager.IMPORTANCE_LOW)
        val status = ChannelNotificationStatus(context)

        assertEquals(SystemDelivery.SILENCED, status.deliveryOf(NotificationKind.Alerting.FINISHED))
        assertEquals(SystemDelivery.ALLOWED, status.deliveryOf(NotificationKind.Alerting.NEEDS_ANSWER))
        assertEquals(SystemDelivery.BLOCKED, status.deliveryOf(NotificationKind.Quiet.PROGRESS))
        assertEquals(SystemDelivery.ALLOWED, status.deliveryOf(NotificationKind.Quiet.CONNECTION))
    }

    private fun addChannel(kind: NotificationKind, importance: Int) =
        manager.createNotificationChannel(NotificationChannel(channelIdOf(kind), "이전", importance))

    private fun importanceOf(kind: NotificationKind): Int = manager.getNotificationChannel(channelIdOf(kind)).importance
}
