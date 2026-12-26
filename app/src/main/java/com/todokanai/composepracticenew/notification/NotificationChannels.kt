package com.todokanai.composepracticenew.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.notificationKindRes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal fun channelIdOf(kind: NotificationKind): String = when (kind) {
    NotificationKind.Alerting.FINISHED -> "Todokanai_FileManager"
    NotificationKind.Alerting.NEEDS_ANSWER -> "needs_answer"
    NotificationKind.Alerting.CONNECTION_LOST -> "connection_lost"
    NotificationKind.Quiet.PROGRESS -> "file_operation"
    NotificationKind.Quiet.CONNECTION -> "ftp_connection"
}

class NotificationChannels @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createAll() = NotificationKind.all.forEach { manager.createNotificationChannel(channelOf(it)) }

    private fun channelOf(kind: NotificationKind): NotificationChannel =
        NotificationChannel(channelIdOf(kind), context.getString(notificationKindRes(kind)), defaultImportanceOf(kind))

    private fun defaultImportanceOf(kind: NotificationKind): Int = when (kind) {
        is NotificationKind.Alerting -> NotificationManager.IMPORTANCE_DEFAULT
        is NotificationKind.Quiet -> NotificationManager.IMPORTANCE_LOW
    }
}
