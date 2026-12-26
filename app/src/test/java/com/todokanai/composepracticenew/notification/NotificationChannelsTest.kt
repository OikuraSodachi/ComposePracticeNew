package com.todokanai.composepracticenew.notification

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.net.Uri
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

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
        assertEquals(NotificationManager.IMPORTANCE_LOW, importanceOf(NotificationKind.Quiet.PROGRESS))
        assertEquals(NotificationManager.IMPORTANCE_NONE, importanceOf(NotificationKind.Alerting.CONNECTION_LOST))
    }

    @Test
    fun `이전 완료 채널과 파일 작업 채널을 끈 선택은 각각 진행률 알림과 서비스 알림에 이어진다`() {
        manager.createNotificationChannel(NotificationChannel("Todokanai_FileManager", "이전", NotificationManager.IMPORTANCE_NONE))
        manager.createNotificationChannel(NotificationChannel("file_operation", "이전", NotificationManager.IMPORTANCE_LOW))

        NotificationChannels(context).createAll()

        assertEquals(NotificationManager.IMPORTANCE_NONE, importanceOf(NotificationKind.Quiet.PROGRESS))
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(FILE_OPERATION_SERVICE_CHANNEL_ID).importance)
    }

    @Test
    fun `바꾸지 않은 채널에서 나뉜 채널은 자기 기본 중요도로 만든다`() {
        addChannel(NotificationKind.Alerting.FINISHED, NotificationManager.IMPORTANCE_DEFAULT)
        addChannel(NotificationKind.Quiet.CONNECTION, NotificationManager.IMPORTANCE_LOW)

        NotificationChannels(context).createAll()

        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(NotificationKind.Alerting.NEEDS_ANSWER))
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(NotificationKind.Alerting.CONNECTION_LOST))
        assertEquals(NotificationManager.IMPORTANCE_LOW, importanceOf(NotificationKind.Quiet.PROGRESS))
    }

    @Test
    fun `사용자가 소리를 없앤 채널에서 나뉜 채널은 소리가 없다`() {
        addChannelWithUserSound(null)

        NotificationChannels(context).createAll()

        assertNull(channelOf(NotificationKind.Alerting.NEEDS_ANSWER).sound)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importanceOf(NotificationKind.Alerting.NEEDS_ANSWER))
    }

    @Test
    fun `사용자가 다른 소리를 고른 채널에서 나뉜 채널은 그 소리를 이어받는다`() {
        val chosen = Uri.parse("content://settings/system/chosen")
        addChannelWithUserSound(chosen)

        NotificationChannels(context).createAll()

        assertEquals(chosen, channelOf(NotificationKind.Alerting.NEEDS_ANSWER).sound)
    }

    @Test
    fun `사용자가 진동을 켠 채널에서 나뉜 채널은 진동을 이어받는다`() {
        val pattern = longArrayOf(0, 100)
        manager.createNotificationChannel(
            NotificationChannel(channelIdOf(NotificationKind.Alerting.FINISHED), "이전", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { vibrationPattern = pattern }
        )

        NotificationChannels(context).createAll()

        assertEquals(true, channelOf(NotificationKind.Alerting.NEEDS_ANSWER).shouldVibrate())
        assertArrayEquals(pattern, channelOf(NotificationKind.Alerting.NEEDS_ANSWER).vibrationPattern)
    }

    @Test
    fun `소리와 진동을 바꾸지 않은 채널에서 나뉜 채널은 기본값으로 만든다`() {
        addChannel(NotificationKind.Alerting.FINISHED, NotificationManager.IMPORTANCE_DEFAULT)

        NotificationChannels(context).createAll()

        val untouched = NotificationChannel("untouched", "기본", NotificationManager.IMPORTANCE_DEFAULT)
        assertEquals(untouched.sound, channelOf(NotificationKind.Alerting.NEEDS_ANSWER).sound)
        assertEquals(false, channelOf(NotificationKind.Alerting.NEEDS_ANSWER).shouldVibrate())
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

    @Test
    fun `시스템에서 잠금화면 표시를 끈 종류를 가려낸다`() {
        manager.createNotificationChannel(
            NotificationChannel(channelIdOf(NotificationKind.Quiet.PROGRESS), "이전", NotificationManager.IMPORTANCE_LOW)
                .apply { lockscreenVisibility = Notification.VISIBILITY_SECRET }
        )
        addChannel(NotificationKind.Quiet.CONNECTION, NotificationManager.IMPORTANCE_LOW)
        val status = ChannelNotificationStatus(context)

        assertEquals(true, status.isHiddenOnLockScreen(NotificationKind.Quiet.PROGRESS))
        assertEquals(false, status.isHiddenOnLockScreen(NotificationKind.Quiet.CONNECTION))
    }

    private fun addChannel(kind: NotificationKind, importance: Int) =
        manager.createNotificationChannel(NotificationChannel(channelIdOf(kind), "이전", importance))

    private fun addChannelWithUserSound(sound: Uri?) {
        val channel = NotificationChannel(channelIdOf(NotificationKind.Alerting.FINISHED), "이전", NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(sound, channel.audioAttributes)
        val soundField = ReflectionHelpers.getStaticField<Int>(NotificationChannel::class.java, "USER_LOCKED_SOUND")
        ReflectionHelpers.callInstanceMethod<Unit>(channel, "lockFields", ClassParameter.from(Int::class.javaPrimitiveType, soundField))
        manager.createNotificationChannel(channel)
    }

    private fun channelOf(kind: NotificationKind): NotificationChannel = manager.getNotificationChannel(channelIdOf(kind))

    private fun importanceOf(kind: NotificationKind): Int = channelOf(kind).importance
}
