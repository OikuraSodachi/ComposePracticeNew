package com.todokanai.composepracticenew.notification

import android.app.Application
import android.graphics.drawable.Animatable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OperationNotificationIconsTest {

    private val application: Application = RuntimeEnvironment.getApplication()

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
