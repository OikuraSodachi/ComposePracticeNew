package com.todokanai.composepracticenew.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.composepracticenew.myobjects.OperationConstants.NOTIFICATION_LAUNCH_FLAGS
import com.todokanai.notificationids.NotificationProcessToken
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class OperationNotificationIntents @Inject constructor(@ApplicationContext private val context: Context) {

    fun openProgress(type: FileOperationType, instanceId: Int, notificationId: NotificationId): PendingIntent? =
        launchIntent()?.apply {
            putExtra(EXTRA_ACTION_KEY, type.intentId)
            putExtra(EXTRA_INSTANCE_ID, instanceId)
            putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
        }?.let { activityPendingIntent(notificationId, it) }

    fun openApp(notificationId: NotificationId): PendingIntent? = launchIntent()?.let { activityPendingIntent(notificationId, it) }

    private fun launchIntent(): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = NOTIFICATION_LAUNCH_FLAGS
        }

    private fun activityPendingIntent(notificationId: NotificationId, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, notificationId.value, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
