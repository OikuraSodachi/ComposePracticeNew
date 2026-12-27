package com.todokanai.composepracticenew.notification

import android.app.Application
import android.graphics.drawable.Animatable
import com.todokanai.composepracticenew.model.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OperationNotificationStatusTest {

    private val application: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `작업 알림의 채널은 상태로 정해진다`() {
        val factory = factoryOf(application, InMemoryNotificationSettings())

        val channels = OperationNotificationStatus.entries.associateWith { factory.builder(it).build().channelId }

        val expected = mapOf(
            OperationNotificationStatus.IN_PROGRESS to channelIdOf(NotificationKind.Quiet.PROGRESS),
            OperationNotificationStatus.NEEDS_ANSWER to channelIdOf(NotificationKind.Alerting.NEEDS_ANSWER),
            OperationNotificationStatus.COMPLETED to channelIdOf(NotificationKind.Alerting.FINISHED),
            OperationNotificationStatus.INTERRUPTED to channelIdOf(NotificationKind.Alerting.FINISHED)
        )
        assertEquals(expected, channels)
    }

    @Test
    fun `작업 알림의 아이콘은 상태마다 다르다`() {
        val icons = OperationNotificationStatus.entries.map(::iconResOf)

        assertEquals(icons.size, icons.toSet().size)
    }

    @Test
    fun `작업 알림의 아이콘은 움직이지 않는다`() {
        OperationNotificationStatus.entries.forEach { status ->
            assertFalse(status.name, application.getDrawable(iconResOf(status)) is Animatable)
        }
    }
}
