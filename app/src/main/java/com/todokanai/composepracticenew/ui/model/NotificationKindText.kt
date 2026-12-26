package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.NotificationKind

@StringRes
fun notificationKindRes(kind: NotificationKind): Int = when (kind) {
    NotificationKind.Alerting.FINISHED -> R.string.notification_kind_finished
    NotificationKind.Alerting.NEEDS_ANSWER -> R.string.notification_kind_needs_answer
    NotificationKind.Alerting.CONNECTION_LOST -> R.string.notification_kind_connection_lost
    NotificationKind.Quiet.PROGRESS -> R.string.notification_kind_progress
    NotificationKind.Quiet.CONNECTION -> R.string.notification_kind_connection
}
