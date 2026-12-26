package com.todokanai.composepracticenew.service

import android.content.Context
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.notification.AppNotificationFactory
import com.todokanai.composepracticenew.notification.NotificationPoster
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

class ConnectionProtectionLoss @Inject constructor(
    @ApplicationContext private val context: Context,
    private val policy: ConnectionServicePolicy,
    private val notifications: AppNotificationFactory,
    private val poster: NotificationPoster,
    @ApplicationScope private val appScope: CoroutineScope
) {

    fun handle() {
        appScope.launch { if (policy.endProtection()) notifyConnectionEnded() }
    }

    private fun notifyConnectionEnded() {
        val notification = notifications.builder(NotificationKind.Alerting.CONNECTION_LOST)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.ftp_protection_lost_notice))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setAutoCancel(true)
            .build()
        poster.postIfPermitted(tag = null, NOTIFICATION_ID, notification)
    }

    private companion object {
        const val NOTIFICATION_ID = 1003
    }
}
