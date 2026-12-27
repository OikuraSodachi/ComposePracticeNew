package com.todokanai.composepracticenew.notification

import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.NotificationKind

enum class OperationNotificationStatus { IN_PROGRESS, NEEDS_ANSWER, COMPLETED, INTERRUPTED }

fun AppNotificationFactory.builder(status: OperationNotificationStatus): NotificationCompat.Builder =
    builder(notificationKindOf(status)).setSmallIcon(iconResOf(status))

private fun notificationKindOf(status: OperationNotificationStatus): NotificationKind = when (status) {
    OperationNotificationStatus.IN_PROGRESS -> NotificationKind.Quiet.PROGRESS
    OperationNotificationStatus.NEEDS_ANSWER -> NotificationKind.Alerting.NEEDS_ANSWER
    OperationNotificationStatus.COMPLETED,
    OperationNotificationStatus.INTERRUPTED -> NotificationKind.Alerting.FINISHED
}

@DrawableRes
internal fun iconResOf(status: OperationNotificationStatus): Int = when (status) {
    OperationNotificationStatus.IN_PROGRESS -> R.drawable.ic_noti_in_progress
    OperationNotificationStatus.NEEDS_ANSWER -> R.drawable.ic_noti_needs_answer
    OperationNotificationStatus.COMPLETED -> R.drawable.ic_noti_completed
    OperationNotificationStatus.INTERRUPTED -> R.drawable.ic_noti_interrupted
}
