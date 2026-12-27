package com.todokanai.composepracticenew.service

import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.notification.OperationNotificationStatus
import com.todokanai.composepracticenew.notification.builder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class FileOperationForegroundService : SelfStoppingForegroundService() {

    @Inject lateinit var policy: FileOperationServicePolicy

    @Inject lateinit var protection: FileOperationProtection

    override val notificationId = NOTIFICATION_ID

    override val foregroundStartType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC

    override fun foregroundNotificationOf(intent: Intent?): Notification = buildForegroundNotification()

    override fun onForegroundEntered(intent: Intent?) = protection.report(requestId(intent), granted = true)

    override suspend fun awaitStop() = policy.awaitStop()

    override fun onStartRefused(intent: Intent?) = protection.report(requestId(intent), granted = false)

    private fun requestId(intent: Intent?): Int = intent?.getIntExtra(EXTRA_REQUEST_ID, NO_REQUEST_ID) ?: NO_REQUEST_ID

    private fun buildForegroundNotification(): Notification =
        notifications.builder(OperationNotificationStatus.IN_PROGRESS)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.file_operation_notification_text))
            .setOngoing(true)
            .build()

    companion object {
        const val NOTIFICATION_ID = 1002
        const val EXTRA_REQUEST_ID = "extra_request_id"
        private const val NO_REQUEST_ID = 0
    }
}
