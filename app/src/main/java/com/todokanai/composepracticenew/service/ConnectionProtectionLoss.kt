package com.todokanai.composepracticenew.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

class ConnectionProtectionLoss @Inject constructor(
    @ApplicationContext private val context: Context,
    private val policy: ConnectionServicePolicy,
    @ApplicationScope private val appScope: CoroutineScope
) {

    fun handle() {
        appScope.launch { if (policy.endProtection()) notifyConnectionEnded() }
    }

    private fun notifyConnectionEnded() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notification = NotificationCompat.Builder(context, FtpForegroundService.CHANNEL_ID)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.ftp_protection_lost_notice))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val NOTIFICATION_ID = 1003
    }
}
