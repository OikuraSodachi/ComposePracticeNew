package com.todokanai.composepracticenew.tools

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.channelIdOf
import com.todokanai.composepracticenew.notification.factoryOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OperationNotificationIdentityTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private val manager = application.getSystemService(NotificationManager::class.java)
    private val notifier =
        MyNotification(application, factoryOf(application, InMemoryNotificationSettings()), NotificationPoster(application), CoroutineScope(Dispatchers.Unconfined))

    @Before
    fun setUp() = shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `알림의 종류가 바뀔 때마다 앞 알림을 지우고 새 알림으로 띄운다`() {
        val shown = listOf(::report, ::ask, ::report, ::ask, ::complete).map { step ->
            step()
            shownIdentity()
        }

        assertEquals(shown.size, shown.toSet().size)
    }

    @Test
    fun `이어서 다시 물으면 앞 질문의 알림을 지우고 새 알림으로 띄운다`() {
        ask()
        val first = shownIdentity()

        ask()

        assertNotEquals(first, shownIdentity())
    }

    @Test
    fun `진행 보고가 이어지면 같은 알림을 갱신한다`() {
        ask()
        report()
        val first = shownIdentity()

        report()

        assertEquals(first, shownIdentity())
    }

    @Test
    fun `답한 뒤 진행을 보고하면 진행 채널의 알림으로 돌아간다`() {
        ask()

        report()

        assertEquals(channelIdOf(NotificationKind.Quiet.PROGRESS), manager.activeNotifications.single().notification.channelId)
    }

    @Test
    fun `답을 기다리는 작업을 취소하면 알림이 남지 않는다`() {
        report()
        ask()

        notifier.cancelNotification(INSTANCE_ID)

        assertEquals(0, manager.activeNotifications.size)
    }

    private fun report() = notifier.progressNotification(ProgressState(FileOperationType.COPY, ProgressPhase.Starting), INSTANCE_ID)

    private fun ask() = notifier.awaitingAnswerNotification(FileOperationType.COPY, QuestionKind.CONFLICT, INSTANCE_ID)

    private fun complete() = notifier.completedNotification(OperationKind.Tracked(FileOperationType.COPY), INSTANCE_ID)

    private fun shownIdentity(): Pair<String?, Int> = manager.activeNotifications.single().let { it.tag to it.id }

    private companion object {
        const val INSTANCE_ID = 1
    }
}
