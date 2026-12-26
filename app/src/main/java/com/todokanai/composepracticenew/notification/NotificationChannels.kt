package com.todokanai.composepracticenew.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.notificationKindRes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal const val FILE_OPERATION_SERVICE_CHANNEL_ID = "file_operation"

internal fun channelIdOf(kind: NotificationKind): String = when (kind) {
    NotificationKind.Alerting.FINISHED -> "Todokanai_FileManager"
    NotificationKind.Alerting.NEEDS_ANSWER -> "needs_answer"
    NotificationKind.Alerting.CONNECTION_LOST -> "connection_lost"
    NotificationKind.Quiet.PROGRESS -> "operation_progress"
    NotificationKind.Quiet.CONNECTION -> "ftp_connection"
}

class NotificationChannels @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createAll() {
        NotificationKind.all.forEach { manager.createNotificationChannel(channelOf(it)) }
        manager.createNotificationChannel(
            NotificationChannel(
                FILE_OPERATION_SERVICE_CHANNEL_ID,
                context.getString(R.string.file_operation_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    private fun channelOf(kind: NotificationKind): NotificationChannel {
        val channel = NotificationChannel(channelIdOf(kind), context.getString(notificationKindRes(kind)), defaultImportanceOf(kind))
        val origin = splitOriginOf(kind)
        if (origin != null && manager.getNotificationChannel(channel.id) == null) inheritUserChoices(channel, origin)
        return channel
    }

    private fun inheritUserChoices(channel: NotificationChannel, originKind: NotificationKind) {
        val origin = manager.getNotificationChannel(channelIdOf(originKind)) ?: return
        if (origin.importance < defaultImportanceOf(originKind)) channel.importance = origin.importance
        if (origin.hasUserSetSound()) channel.setSound(origin.sound, origin.audioAttributes)
        if (origin.shouldVibrate()) {
            channel.vibrationPattern = origin.vibrationPattern
            channel.enableVibration(true)
        }
    }

    private fun defaultImportanceOf(kind: NotificationKind): Int = when (kind) {
        is NotificationKind.Alerting -> NotificationManager.IMPORTANCE_DEFAULT
        is NotificationKind.Quiet -> NotificationManager.IMPORTANCE_LOW
    }

    private fun splitOriginOf(kind: NotificationKind): NotificationKind? = when (kind) {
        NotificationKind.Alerting.NEEDS_ANSWER, NotificationKind.Quiet.PROGRESS -> NotificationKind.Alerting.FINISHED
        NotificationKind.Alerting.CONNECTION_LOST -> NotificationKind.Quiet.CONNECTION
        NotificationKind.Alerting.FINISHED, NotificationKind.Quiet.CONNECTION -> null
    }
}
