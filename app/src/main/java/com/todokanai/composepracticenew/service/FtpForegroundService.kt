package com.todokanai.composepracticenew.service

import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import com.todokanai.composepracticenew.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class FtpForegroundService : SelfStoppingForegroundService() {

    @Inject
    lateinit var policy: ConnectionServicePolicy

    @Inject
    lateinit var protectionLoss: ConnectionProtectionLoss

    override val notificationId = NOTIFICATION_ID

    override val foregroundStartType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC

    override fun foregroundNotificationOf(intent: Intent?): Notification =
        buildForegroundNotification(intent?.getStringExtra(EXTRA_SERVER_LABEL).orEmpty())

    override suspend fun awaitStop() = policy.awaitStop()

    override fun onTimeLimitReached() = protectionLoss.handle()

    override fun onStartRefused(intent: Intent?) = protectionLoss.handle()

    private fun buildForegroundNotification(serverLabel: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(serverLabel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()

    companion object {
        const val EXTRA_SERVER_LABEL = "extra_server_label"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "ftp_connection"
    }
}
