package com.todokanai.composepracticenew.notification

import android.app.NotificationManager
import android.content.Context
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

interface SystemNotificationStatus {
    fun isAppBlocked(): Boolean

    fun deliveryOf(kind: NotificationKind): SystemDelivery
}

class ChannelNotificationStatus @Inject constructor(@ApplicationContext context: Context) : SystemNotificationStatus {

    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun isAppBlocked(): Boolean = !manager.areNotificationsEnabled()

    override fun deliveryOf(kind: NotificationKind): SystemDelivery {
        val channel = checkNotNull(manager.getNotificationChannel(channelIdOf(kind))) { "channel of $kind is not created" }
        return when {
            channel.importance == NotificationManager.IMPORTANCE_NONE -> SystemDelivery.BLOCKED
            kind is NotificationKind.Alerting && (channel.importance < NotificationManager.IMPORTANCE_DEFAULT || channel.sound == null) ->
                SystemDelivery.SILENCED
            else -> SystemDelivery.ALLOWED
        }
    }
}
