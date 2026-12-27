package com.todokanai.composepracticenew.notification

import androidx.annotation.DrawableRes
import com.todokanai.composepracticenew.R

enum class OperationNotificationStatus { IN_PROGRESS, NEEDS_ANSWER, COMPLETED, INTERRUPTED }

@DrawableRes
fun iconResOf(status: OperationNotificationStatus): Int = when (status) {
    OperationNotificationStatus.IN_PROGRESS -> R.drawable.ic_noti_in_progress
    OperationNotificationStatus.NEEDS_ANSWER -> R.drawable.ic_noti_needs_answer
    OperationNotificationStatus.COMPLETED -> R.drawable.ic_noti_completed
    OperationNotificationStatus.INTERRUPTED -> R.drawable.ic_noti_interrupted
}
