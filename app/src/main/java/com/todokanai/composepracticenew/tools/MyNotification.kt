package com.todokanai.composepracticenew.tools

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.os.bundleOf
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.composepracticenew.myobjects.OperationConstants.NOTIFICATION_LAUNCH_FLAGS
import com.todokanai.composepracticenew.notification.AppNotificationFactory
import com.todokanai.composepracticenew.notification.NotificationPoster
import com.todokanai.composepracticenew.notification.OperationNotificationStatus
import com.todokanai.composepracticenew.notification.iconResOf
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.ui.model.ByteAmountModel
import com.todokanai.composepracticenew.ui.model.IndeterminatePhaseModel
import com.todokanai.composepracticenew.ui.model.KnownSizeProgressModel
import com.todokanai.composepracticenew.ui.model.ProgressPhaseModel
import com.todokanai.composepracticenew.ui.model.completionTextRes
import com.todokanai.composepracticenew.ui.model.knownPartTextOf
import com.todokanai.composepracticenew.ui.model.operationLabelRes
import com.todokanai.composepracticenew.ui.model.percent
import com.todokanai.composepracticenew.ui.model.phaseTextOf
import com.todokanai.composepracticenew.ui.model.remainingTimeTextOf
import com.todokanai.composepracticenew.ui.model.sizeText
import com.todokanai.composepracticenew.ui.model.toModel
import com.todokanai.composepracticenew.ui.model.unknownFilesTextOf
import com.todokanai.notificationids.NotificationIds
import com.todokanai.notificationids.NotificationProcessToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

@Singleton
class MyNotification @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notifications: AppNotificationFactory,
    private val poster: NotificationPoster,
    @ApplicationScope private val appScope: CoroutineScope
) : FileOperationNotifier, LeftoverProgressNotifications {
    private val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val ids = NotificationIds<Int> { activeOperationNotificationIds() }

    private val awaitingAnswer = ConcurrentHashMap.newKeySet<Int>()

    override fun progressNotification(state: ProgressState, instanceId: Int) {
        if (awaitingAnswer.remove(instanceId)) discardNotification(instanceId)
        val type = state.operationType
        when (val phase = state.toModel().phase) {
            ProgressPhaseModel.Starting -> showStartingProgress(type, instanceId)
            is IndeterminatePhaseModel -> showIndeterminateProgress(type, phase, instanceId)
            is ProgressPhaseModel.Counted -> showCountProgress(type, phase, state.remaining, instanceId)
            is ProgressPhaseModel.Bytes -> showPercentProgress(type, phase, state.remaining, instanceId)
        }
    }

    override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {
        discardNotification(instanceId)
        awaitingAnswer.add(instanceId)
        val notificationId = ids.idFor(instanceId)
        val builder = operationBuilder(NotificationKind.Alerting.NEEDS_ANSWER, OperationNotificationStatus.NEEDS_ANSWER, operationType)
            .setContentText(context.getString(awaitingAnswerTextRes(kind)))
            .setOngoing(true)
            .setContentIntent(buildAppOnlyClickIntent(notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    private fun showStartingProgress(type: FileOperationType, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    private fun showIndeterminateProgress(type: FileOperationType, phase: IndeterminatePhaseModel, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setContentText(phaseTextOf(phase).resolve(context))
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    private fun showCountProgress(type: FileOperationType, phase: ProgressPhaseModel.Counted, remaining: Duration?, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setOngoing(true)
            .setProgress(100, phase.percent, false)
            .setSubText(remainingText(remaining))
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
            .withDetail(
                summaryText(phase.currentName, "${phase.processed} / ${phase.total}"),
                listOf(phase.currentName, fileCountText(phase.processed, phase.total))
            )
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    private fun showPercentProgress(type: FileOperationType, phase: ProgressPhaseModel.Bytes, remaining: Duration?, instanceId: Int) {
        val progress = phase.percent()
        val notificationId = ids.idFor(instanceId)
        val progressText = progress?.let { "$it%" }
        val builder = progressBuilder(type)
            .setOngoing(progress == null || progress < 100)
            .setProgress(100, progress ?: 0, progress == null)
            .setSubText(remainingText(remaining))
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
            .withDetail(summaryText(phase.currentFile?.name, progressText), byteDetailLines(type, phase, progressText))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    private fun remainingText(remaining: Duration?): String? = remaining?.let { remainingTimeTextOf(it).resolve(context) }

    private fun summaryText(fileName: String?, progressText: String?): String? =
        listOfNotNull(fileName, progressText).joinToString(" · ").ifEmpty { null }

    private fun byteDetailLines(type: FileOperationType, phase: ProgressPhaseModel.Bytes, progressText: String?): List<String> {
        val knownSizeLines = when (val amount = phase.amount) {
            is ByteAmountModel.Known -> emptyList()
            is ByteAmountModel.PartlyUnknown -> knownSizeLines(amount.knownSize, type)
        }
        return listOfNotNull(
            phase.currentFile?.name,
            listOfNotNull(phase.sizeText(), progressText).joinToString(" · "),
        ) + knownSizeLines + fileCountText(phase.fileIndex, phase.fileCount)
    }

    private fun fileCountText(index: Int, total: Int): String = context.getString(R.string.progress_file_count, index, total)

    private fun knownSizeLines(knownSize: KnownSizeProgressModel, operationType: FileOperationType): List<String> = listOfNotNull(
        knownSize.progress?.let { "${knownPartTextOf(it).resolve(context)} · ${knownSize.writtenSize} / ${knownSize.totalSize}" },
        unknownFilesTextOf(knownSize, operationType).resolve(context)
    )

    private fun NotificationCompat.Builder.withDetail(summary: String?, lines: List<String>): NotificationCompat.Builder {
        setContentText(summary)
        if (lines.isNotEmpty()) setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        return this
    }

    private fun progressBuilder(type: FileOperationType): NotificationCompat.Builder =
        operationBuilder(NotificationKind.Quiet.PROGRESS, OperationNotificationStatus.IN_PROGRESS, type)

    private fun operationBuilder(kind: NotificationKind, status: OperationNotificationStatus, type: FileOperationType): NotificationCompat.Builder =
        notifications.builder(kind)
            .setSmallIcon(iconResOf(status))
            .setContentTitle(titleFor(type))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(bundleOf(EXTRA_ACTION_KEY to type.id))

    private fun titleFor(type: FileOperationType?): String = context.getString(operationLabelRes(type))

    private fun buildClickIntent(operationTypeId: Int, instanceId: Int, notificationId: Int): PendingIntent? {
        val intent = launchIntent()?.apply {
            putExtra(EXTRA_ACTION_KEY, operationTypeId)
            putExtra(EXTRA_INSTANCE_ID, instanceId)
            putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
        } ?: return null
        return activityPendingIntent(notificationId, intent)
    }

    private fun buildAppOnlyClickIntent(notificationId: Int): PendingIntent? =
        launchIntent()?.let { activityPendingIntent(notificationId, it) }

    private fun launchIntent(): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = NOTIFICATION_LAUNCH_FLAGS
        }

    private fun activityPendingIntent(notificationId: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun notifyIfPermitted(tag: String, notificationId: Int, builder: NotificationCompat.Builder) =
        poster.postIfPermitted(tag, notificationId, builder.build())

    private fun activeOperationNotificationIds(): List<Int> =
        notificationManager.activeNotifications
            .filter { it.tag == PROGRESS_TAG || it.tag == COMPLETED_TAG }
            .map { it.id }

    override fun completedNotification(kind: OperationKind, instanceId: Int) {
        cancelProgress(instanceId)
        val notificationId = ids.idFor(instanceId)
        notifyIfPermitted(COMPLETED_TAG, notificationId, finishedBuilder(OperationNotificationStatus.COMPLETED, notificationId).setContentText(context.getString(completionTextRes(kind))))
        ids.release(instanceId)
        awaitingAnswer.remove(instanceId)
    }

    override fun cancelNotification(instanceId: Int) {
        discardNotification(instanceId)
        awaitingAnswer.remove(instanceId)
    }

    override fun interruptLeftoverProgress() {
        val leftovers = shownProgress()
        if (leftovers.isEmpty()) return
        appScope.launch {
            notifications.settings.filterNotNull().first()
            stillShown(leftovers).forEach { leftover ->
                showInterrupted(leftover)
                notificationManager.cancel(PROGRESS_TAG, leftover.id)
            }
        }
    }

    private fun shownProgress(): List<StatusBarNotification> =
        notificationManager.activeNotifications.filter { it.tag == PROGRESS_TAG }

    private fun stillShown(leftovers: List<StatusBarNotification>): List<StatusBarNotification> {
        val shown = shownProgress().map { it.id to it.postTime }.toSet()
        return leftovers.filter { (it.id to it.postTime) in shown }
    }

    private fun showInterrupted(leftover: StatusBarNotification) {
        val builder = finishedBuilder(OperationNotificationStatus.INTERRUPTED, leftover.id)
            .setContentTitle(titleFor(operationTypeOf(leftover)))
            .setContentText(context.getString(R.string.noti_operation_interrupted))
        notifyIfPermitted(COMPLETED_TAG, leftover.id, builder)
    }

    private fun finishedBuilder(status: OperationNotificationStatus, notificationId: Int): NotificationCompat.Builder =
        notifications.builder(NotificationKind.Alerting.FINISHED)
            .setSmallIcon(iconResOf(status))
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildAppOnlyClickIntent(notificationId))
            .setAutoCancel(true)

    private fun operationTypeOf(notification: StatusBarNotification): FileOperationType? =
        FileOperationType.fromId(notification.notification.extras.getInt(EXTRA_ACTION_KEY, 0))

    private fun discardNotification(instanceId: Int) {
        cancelProgress(instanceId)
        ids.release(instanceId)
    }

    private fun cancelProgress(instanceId: Int) {
        notificationManager.cancel(PROGRESS_TAG, ids.idFor(instanceId))
    }

    private companion object {
        const val PROGRESS_TAG = "file_operation"

        const val COMPLETED_TAG = "file_operation_completed"
    }
}

private fun awaitingAnswerTextRes(kind: QuestionKind): Int = when (kind) {
    QuestionKind.CONFLICT -> R.string.noti_write_conflict_awaiting
    QuestionKind.ARCHIVE_PASSWORD -> R.string.noti_archive_password_awaiting
}
