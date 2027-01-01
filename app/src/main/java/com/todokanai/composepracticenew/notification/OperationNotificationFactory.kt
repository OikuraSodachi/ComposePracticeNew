package com.todokanai.composepracticenew.notification

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.os.bundleOf
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.ui.model.IndeterminatePhaseModel
import com.todokanai.composepracticenew.ui.model.ProgressPhaseModel
import com.todokanai.composepracticenew.ui.model.completionTextRes
import com.todokanai.composepracticenew.ui.model.operationLabelRes
import com.todokanai.composepracticenew.ui.model.percent
import com.todokanai.composepracticenew.ui.model.toModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class OperationNotificationFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notifications: AppNotificationFactory,
    private val intents: OperationNotificationIntents,
    private val texts: ProgressNotificationTexts,
) {

    fun progress(state: ProgressState, instanceId: Int, notificationId: NotificationId): Notification {
        val type = state.operationType
        val builder = operationBuilder(OperationNotificationStatus.IN_PROGRESS, type)
            .setOngoing(true)
            .setContentIntent(intents.openProgress(type, instanceId, notificationId))
        when (val phase = state.toModel().phase) {
            ProgressPhaseModel.Starting -> builder.setProgress(0, 0, true)
            is IndeterminatePhaseModel -> builder.setContentText(texts.phaseText(phase)).setProgress(0, 0, true)
            is ProgressPhaseModel.Counted -> builder
                .setProgress(100, phase.percent, false)
                .setSubText(texts.remainingText(state.remaining))
                .setDetail(texts.countDetail(phase))
            is ProgressPhaseModel.Bytes -> {
                val percent = phase.percent()
                builder
                    .setOngoing(percent == null || percent < 100)
                    .setProgress(100, percent ?: 0, percent == null)
                    .setSubText(texts.remainingText(state.remaining))
                    .setDetail(texts.byteDetail(type, phase))
            }
        }
        return builder.build()
    }

    fun awaitingAnswer(type: FileOperationType, kind: QuestionKind, notificationId: NotificationId): Notification =
        operationBuilder(OperationNotificationStatus.NEEDS_ANSWER, type)
            .setContentText(context.getString(awaitingAnswerTextRes(kind)))
            .setOngoing(true)
            .setContentIntent(intents.openApp(notificationId))
            .build()

    fun completed(kind: OperationKind, notificationId: NotificationId): Notification =
        finishedBuilder(OperationNotificationStatus.COMPLETED, notificationId)
            .setContentText(context.getString(completionTextRes(kind)))
            .build()

    fun interrupted(leftover: Notification, notificationId: NotificationId): Notification =
        finishedBuilder(OperationNotificationStatus.INTERRUPTED, notificationId)
            .setContentTitle(titleFor(operationTypeOf(leftover)))
            .setContentText(context.getString(R.string.noti_operation_interrupted))
            .build()

    private fun operationBuilder(status: OperationNotificationStatus, type: FileOperationType): NotificationCompat.Builder =
        notifications.builder(status)
            .setContentTitle(titleFor(type))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(bundleOf(EXTRA_ACTION_KEY to type.intentId))

    private fun finishedBuilder(status: OperationNotificationStatus, notificationId: NotificationId): NotificationCompat.Builder =
        notifications.builder(status)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(intents.openApp(notificationId))
            .setAutoCancel(true)

    private fun NotificationCompat.Builder.setDetail(detail: ProgressNotificationDetail): NotificationCompat.Builder {
        setContentText(detail.summary)
        if (detail.lines.isNotEmpty()) setStyle(NotificationCompat.BigTextStyle().bigText(detail.lines.joinToString("\n")))
        return this
    }

    private fun titleFor(type: FileOperationType?): String = context.getString(operationLabelRes(type))

    private fun operationTypeOf(notification: Notification): FileOperationType? =
        fileOperationTypeOf(notification.extras.getInt(EXTRA_ACTION_KEY, 0))
}

private fun awaitingAnswerTextRes(kind: QuestionKind): Int = when (kind) {
    QuestionKind.CONFLICT -> R.string.noti_write_conflict_awaiting
    QuestionKind.ARCHIVE_PASSWORD -> R.string.noti_archive_password_awaiting
}
