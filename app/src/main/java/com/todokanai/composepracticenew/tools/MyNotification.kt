package com.todokanai.composepracticenew.tools

import android.app.NotificationManager
import android.content.Context
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.notification.NotificationId
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.OperationNotificationFactory
import com.todokanai.composepracticenew.notification.OperationNotificationTags
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.notificationids.NotificationIds
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MyNotification @Inject constructor(
    @ApplicationContext context: Context,
    private val notifications: OperationNotificationFactory,
    private val poster: NotificationPoster,
) : FileOperationNotifier {
    private val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val ids = NotificationIds<Int> { activeOperationNotificationIds() }

    private val awaitingAnswer = ConcurrentHashMap.newKeySet<Int>()

    override fun progressNotification(state: ProgressState, instanceId: Int) {
        if (awaitingAnswer.remove(instanceId)) discardNotification(instanceId)
        val notificationId = NotificationId(ids.idFor(instanceId))
        poster.postIfPermitted(OperationNotificationTags.PROGRESS, notificationId.value, notifications.progress(state, instanceId, notificationId))
    }

    override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {
        discardNotification(instanceId)
        awaitingAnswer.add(instanceId)
        val notificationId = NotificationId(ids.idFor(instanceId))
        poster.postIfPermitted(OperationNotificationTags.PROGRESS, notificationId.value, notifications.awaitingAnswer(operationType, kind, notificationId))
    }

    override fun completedNotification(kind: OperationKind, instanceId: Int) {
        cancelProgress(instanceId)
        val notificationId = NotificationId(ids.idFor(instanceId))
        poster.postIfPermitted(OperationNotificationTags.COMPLETED, notificationId.value, notifications.completed(kind, notificationId))
        ids.release(instanceId)
        awaitingAnswer.remove(instanceId)
    }

    override fun cancelNotification(instanceId: Int) {
        discardNotification(instanceId)
        awaitingAnswer.remove(instanceId)
    }

    private fun activeOperationNotificationIds(): List<Int> =
        notificationManager.activeNotifications
            .filter { it.tag == OperationNotificationTags.PROGRESS || it.tag == OperationNotificationTags.COMPLETED }
            .map { it.id }

    private fun discardNotification(instanceId: Int) {
        cancelProgress(instanceId)
        ids.release(instanceId)
    }

    private fun cancelProgress(instanceId: Int) {
        notificationManager.cancel(OperationNotificationTags.PROGRESS, ids.idFor(instanceId))
    }
}
