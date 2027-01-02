package com.todokanai.composepracticenew.tools

import android.app.NotificationManager
import android.content.Context
import android.service.notification.StatusBarNotification
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.notification.AppNotificationFactory
import com.todokanai.composepracticenew.notification.NotificationId
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.OperationNotificationFactory
import com.todokanai.composepracticenew.notification.OperationNotificationTags
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

class LeftoverProgressInterruption @Inject constructor(
    @ApplicationContext context: Context,
    private val notifications: AppNotificationFactory,
    private val operationNotifications: OperationNotificationFactory,
    private val poster: NotificationPoster,
    @ApplicationScope private val appScope: CoroutineScope
) : LeftoverProgressNotifications {
    private val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun interruptLeftoverProgress() {
        val leftovers = shownProgress()
        if (leftovers.isEmpty()) return
        appScope.launch {
            notifications.settings.filterNotNull().first()
            stillShown(leftovers).forEach { leftover ->
                poster.postIfPermitted(
                    OperationNotificationTags.COMPLETED, leftover.id, operationNotifications.interrupted(leftover.notification, NotificationId(leftover.id))
                )
                notificationManager.cancel(OperationNotificationTags.PROGRESS, leftover.id)
            }
        }
    }

    private fun shownProgress(): List<StatusBarNotification> =
        notificationManager.activeNotifications.filter { it.tag == OperationNotificationTags.PROGRESS }

    private fun stillShown(leftovers: List<StatusBarNotification>): List<StatusBarNotification> {
        val shown = shownProgress().map { it.id to it.postTime }.toSet()
        return leftovers.filter { (it.id to it.postTime) in shown }
    }
}
