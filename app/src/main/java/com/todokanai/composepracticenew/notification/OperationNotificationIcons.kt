package com.todokanai.composepracticenew.notification

import android.R
import androidx.annotation.DrawableRes

enum class OperationNotificationStatus { IN_PROGRESS, NEEDS_ANSWER, COMPLETED, INTERRUPTED }

@DrawableRes
fun iconResOf(status: OperationNotificationStatus): Int = when (status) {
    OperationNotificationStatus.IN_PROGRESS,
    OperationNotificationStatus.NEEDS_ANSWER,
    OperationNotificationStatus.COMPLETED,
    OperationNotificationStatus.INTERRUPTED -> R.drawable.stat_sys_upload
}
