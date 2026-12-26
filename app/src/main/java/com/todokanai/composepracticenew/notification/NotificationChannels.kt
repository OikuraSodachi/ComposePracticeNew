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

    fun createAll() {
        NotificationKind.all.forEach { kind ->
            manager.createNotificationChannel(
                NotificationChannel(channelIdOf(kind), context.getString(notificationKindRes(kind)), importanceFor(kind))
            )
        }
    }

    private fun importanceFor(kind: NotificationKind): Int {
        val default = defaultImportanceOf(kind)
        val origin = splitOriginOf(kind) ?: return default
        if (manager.getNotificationChannel(channelIdOf(kind)) != null) return default
        val loweredImportance = manager.getNotificationChannel(channelIdOf(origin))?.importance
            ?.takeIf { it < defaultImportanceOf(origin) }
        return loweredImportance ?: default
    }

    private fun defaultImportanceOf(kind: NotificationKind): Int = when (kind) {
        is NotificationKind.Alerting -> NotificationManager.IMPORTANCE_DEFAULT
        is NotificationKind.Quiet -> NotificationManager.IMPORTANCE_LOW
    }

    private fun splitOriginOf(kind: NotificationKind): NotificationKind? = when (kind) {
        NotificationKind.Alerting.NEEDS_ANSWER -> NotificationKind.Alerting.FINISHED
        NotificationKind.Alerting.CONNECTION_LOST -> NotificationKind.Quiet.CONNECTION
        NotificationKind.Alerting.FINISHED, NotificationKind.Quiet.PROGRESS, NotificationKind.Quiet.CONNECTION -> null
    }
}
