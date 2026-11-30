package com.todokanai.composepracticenew.tools

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.myobjects.OperationConstants.CHANNEL_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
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
import com.todokanai.composepracticenew.ui.model.sizeText
import com.todokanai.composepracticenew.ui.model.toModel
import com.todokanai.composepracticenew.ui.model.unknownFilesTextOf
import com.todokanai.notificationids.NotificationIds
import com.todokanai.notificationids.NotificationProcessToken
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 파일 작업 진행/완료 알림을 발송하는 싱글톤.
 * 작업 종류별 표시 방식은 [FileOperationType]에 대한 exhaustive `when`으로 매핑해 새 작업 추가 시 누락이 컴파일 단계에서 드러난다.
 * 작업의 알림 id와 PendingIntent requestCode는 작업 인스턴스 ID가 아니라 [NotificationIds]가 붙인 알림 id다.
 * @param context 알림 생성·발송에 사용하는 애플리케이션 Context
 */
@Singleton
class MyNotification @Inject constructor(@ApplicationContext private val context: Context) : FileOperationNotifier, LeftoverProgressNotifications {
    private val channelId = CHANNEL_ID
    private val icon = android.R.drawable.stat_sys_upload
    private val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** 작업별 알림 id. 이전 프로세스가 남긴 파일 작업 알림의 id를 피해 붙인다. */
    private val ids = NotificationIds<Int> { activeOperationNotificationIds() }

    /**
     * 단계마다 표시 방식을 고른다. 모든 단계가 알림을 그린다 — 답한 뒤 마지막 상태를 다시 그려 '확인 필요' 알림을 되돌리므로,
     * 그리지 않는 단계가 있으면 첫 보고 전에 물은 작업의 알림이 답한 뒤에도 '확인 필요'로 남는다.
     */
    override fun progressNotification(state: ProgressState, instanceId: Int) {
        val type = state.operationType
        when (val phase = state.toModel().phase) {
            ProgressPhaseModel.Starting -> showStartingProgress(type, instanceId)
            is IndeterminatePhaseModel -> showIndeterminateProgress(type, phase, instanceId)
            is ProgressPhaseModel.Counted -> showCountProgress(type, phase, instanceId)
            is ProgressPhaseModel.Bytes -> showPercentProgress(type, phase, instanceId)
        }
    }

    /**
     * 진행 알림을 지우고 답을 기다리는 알림을 새로 띄운다. 누르면 앱만 연다 — 질문은 화면이 보이면 화면 호스트가 띄우고, 진행률 다이얼로그를 함께 열면 질문과 겹친다.
     * 덮어쓰지 않고 지운 뒤 새로 띄우는 것은 [completedNotification]과 같은 이유다(직전 진행 갱신이 몰렸으면 갱신이 버려질 수 있음).
     * 답한 뒤의 진행 보고가 같은 알림을 진행 알림으로 되돌린다.
     */
    override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {
        cancelProgress(instanceId)
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(operationType)
            .setContentText(context.getString(awaitingAnswerTextRes(kind)))
            .setOngoing(true)
            .setContentIntent(buildAppOnlyClickIntent(notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    /** 아직 셀 것이 없는 시작 상태를 불확정 막대로 표시한다 — 퍼센트를 0%로 지어내지 않고 진행 중임만 보이도록. */
    private fun showStartingProgress(type: FileOperationType, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    /** 퍼센트 없이 보이는 단계(준비 단계, 비밀번호 확인)를 불확정 막대와 단계의 문구로 표시한다 — 전체를 모르거나 셀 수 없는 동안에도 작업이 진행 중임을 보이도록. */
    private fun showIndeterminateProgress(type: FileOperationType, phase: IndeterminatePhaseModel, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setContentText(phaseTextOf(phase).resolve(context))
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    /** 처리한 항목 수 / 전체 항목 수로 진행 알림을 표시한다. */
    private fun showCountProgress(type: FileOperationType, phase: ProgressPhaseModel.Counted, instanceId: Int) {
        val notificationId = ids.idFor(instanceId)
        val builder = progressBuilder(type)
            .setOngoing(true)
            .setProgress(100, phase.percent, false)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
            .withDetail(
                summaryText(phase.currentName, "${phase.processed} / ${phase.total}"),
                listOf(phase.currentName, fileCountText(phase.processed, phase.total))
            )
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    /** 퍼센트 진행률로 진행 알림을 표시한다. 전체 크기를 몰라 진행률이 없으면 불확정 막대로 진행 중임만 표시한다. */
    private fun showPercentProgress(type: FileOperationType, phase: ProgressPhaseModel.Bytes, instanceId: Int) {
        val progress = phase.percent()
        val notificationId = ids.idFor(instanceId)
        val progressText = progress?.let { "$it%" }
        val builder = progressBuilder(type)
            .setOngoing(progress == null || progress < 100)
            .setProgress(100, progress ?: 0, progress == null)
            .setContentIntent(buildClickIntent(type.id, instanceId, notificationId))
            .withDetail(summaryText(phase.currentFile?.name, progressText), byteDetailLines(type, phase, progressText))
        notifyIfPermitted(PROGRESS_TAG, notificationId, builder)
    }

    /**
     * 접힌 알림의 한 줄 문구를 만든다 — 현재 파일명과 진행(퍼센트 또는 처리 수)을 잇는다.
     * @param fileName 현재 처리 중인 파일명. 모르면 null
     * @param progressText 진행 문구. 없으면 null
     * @return 한 줄 문구. 둘 다 없으면 null
     */
    private fun summaryText(fileName: String?, progressText: String?): String? =
        listOfNotNull(fileName, progressText).joinToString(" · ").ifEmpty { null }

    /**
     * 바이트 진행의 펼친 알림 줄들을 만든다: 현재 파일명, 처리한 크기(와 퍼센트), 크기를 모르는 파일이 섞였으면 크기를 아는 부분과 모르는 부분의 진행, 처리한 파일 수.
     * 크기를 아는 부분과 모르는 부분은 진행 다이얼로그처럼 나눠 보인다 — 아는 부분의 처리 / 전체만 보이면 작업 전체의 진행으로 읽혀, 모르는 파일을 처리하는 동안 끝난 것처럼 보인다.
     * @param type 작업 종류
     * @param phase 바이트 진행
     * @param progressText 크기 줄에 붙일 퍼센트 문구. 없으면 null
     * @return 보일 줄 목록. 정보가 없는 줄은 빠진다
     */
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

    /** 처리한 파일 수 줄. 진행 다이얼로그와 같은 문구를 쓴다. */
    private fun fileCountText(index: Int, total: Int): String = context.getString(R.string.progress_file_count, index, total)

    /**
     * 크기를 모르는 파일이 섞인 작업에서 크기를 아는 부분의 진행 줄과 크기를 모르는 파일의 처리 줄을 만든다. 진행 다이얼로그와 같은 문구를 쓴다.
     * @param knownSize 크기를 아는 부분과 모르는 부분의 진행
     * @param operationType 작업 종류 — 크기를 모르는 파일의 처리 문구(받음·보냄·처리)를 고른다
     * @return 아는 부분의 줄(퍼센트를 낼 수 없으면 빠진다)과 모르는 부분의 줄
     */
    private fun knownSizeLines(knownSize: KnownSizeProgressModel, operationType: FileOperationType): List<String> = listOfNotNull(
        knownSize.progress?.let { "${knownPartTextOf(it).resolve(context)} · ${knownSize.writtenSize} / ${knownSize.totalSize}" },
        unknownFilesTextOf(knownSize, operationType).resolve(context)
    )

    /**
     * 접힌 알림에 [summary]를, 펼친 알림에 [lines]를 줄마다 보이게 한다.
     * @param summary 접힌 알림의 한 줄 문구
     * @param lines 펼친 알림의 줄들. 비었으면 펼친 모양을 따로 두지 않는다
     * @return 이 Builder
     */
    private fun NotificationCompat.Builder.withDetail(summary: String?, lines: List<String>): NotificationCompat.Builder {
        setContentText(summary)
        if (lines.isNotEmpty()) setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        return this
    }

    /**
     * [type] 작업의 진행 알림(답을 기다리는 알림 포함)에 공통인 설정을 담은 Builder를 만든다.
     * 작업 종류를 알림 extras에 남겨, 이 프로세스가 죽은 뒤 다음 프로세스가 그 알림을 중단 알림으로 바꿀 때([interruptLeftoverProgress]) 제목을 정할 수 있게 한다.
     */
    private fun progressBuilder(type: FileOperationType): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(icon)
            .setContentTitle(titleFor(type))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(bundleOf(EXTRA_ACTION_KEY to (type?.id ?: 0)))

    /** 작업 종류별 진행 알림 제목을 반환한다. 진행 다이얼로그와 같은 문구를 쓴다. */
    private fun titleFor(type: FileOperationType?): String = context.getString(operationLabelRes(type))

    /**
     * 알림 클릭 시 앱을 열고 [instanceId] 작업의 진행률 다이얼로그를 띄우는 PendingIntent를 만든다.
     * requestCode를 그 작업의 알림 id로 두어, 같은 종류의 작업이 여럿이어도 알림마다 자기 작업을 가리키는 intent를 갖게 한다.
     * 작업 인스턴스 ID는 이 프로세스에서만 유효하므로 이 프로세스의 값([NotificationProcessToken])을 함께 담는다.
     */
    private fun buildClickIntent(operationTypeId: Int, instanceId: Int, notificationId: Int): PendingIntent? {
        val intent = launchIntent()?.apply {
            putExtra(EXTRA_ACTION_KEY, operationTypeId)
            putExtra(EXTRA_INSTANCE_ID, instanceId)
            putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
        } ?: return null
        return activityPendingIntent(notificationId, intent)
    }

    /**
     * 앱만 여는 PendingIntent를 만든다(완료·중단 알림, 답을 기다리는 알림). 끝난 작업은 진행 상태가 지워져 띄울 진행률 다이얼로그가 없고, 답을 기다리는 작업은 질문이 진행률 다이얼로그와 겹치므로 작업을 가리키지 않는다.
     * requestCode는 진행 알림과 같은 그 작업의 알림 id라 같은 PendingIntent를 덮어쓴다 — 완료 때 진행 알림은 취소되므로 그 작업 extras를 쓰는 알림은 남지 않는다.
     */
    private fun buildAppOnlyClickIntent(notificationId: Int): PendingIntent? =
        launchIntent()?.let { activityPendingIntent(notificationId, it) }

    /** 앱의 시작 Activity를 여는 intent. 앱이 이미 열려 있으면 새로 쌓지 않고 그 Activity로 돌아간다. */
    private fun launchIntent(): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    /** [intent]로 Activity를 여는 PendingIntent를 알림 id [notificationId]를 requestCode로 만든다. 같은 requestCode의 이전 intent는 덮어쓴다. */
    private fun activityPendingIntent(notificationId: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * 알림 권한이 있을 때만 [builder]의 알림을 알림 id [notificationId]의 [tag] 알림으로 발송한다.
     * 알림 정체성은 (tag, id) 쌍이므로 태그를 붙여, 같은 정수를 쓰는 포그라운드 서비스 알림(태그 없음)을 덮어쓰지 않게 한다.
     */
    private fun notifyIfPermitted(tag: String, notificationId: Int, builder: NotificationCompat.Builder) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(context).notify(tag, notificationId, builder.build())
    }

    /** 알림함에 남아 있는 이 앱의 파일 작업 알림(진행·완료)의 id들. 이전 프로세스가 남긴 알림도 포함한다. */
    private fun activeOperationNotificationIds(): List<Int> =
        notificationManager.activeNotifications
            .filter { it.tag == PROGRESS_TAG || it.tag == COMPLETED_TAG }
            .map { it.id }

    /**
     * 진행 알림을 취소하고 완료 알림을 새 알림으로 띄운다. 누르면 앱을 열고 알림을 지운다 — 모든 알림이 탭에 반응하도록 한다.
     * 진행 알림을 덮어쓰지 않는 것은, 시스템이 앱별 알림 갱신 빈도 한도를 넘은 갱신을 말없이 버리기 때문이다(진행이 끝난 진행 막대만 예외).
     * 진행 보고가 몰린 직후 완료를 갱신으로 보내면 버려져 진행 알림이 남을 수 있다. 취소와 새 알림은 이 한도를 받지 않고,
     * 취소는 아직 게시 전인 같은 알림의 갱신이 게시된 뒤에 적용된다.
     */
    override fun completedNotification(kind: OperationKind, instanceId: Int) {
        cancelProgress(instanceId)
        val notificationId = ids.idFor(instanceId)
        notifyIfPermitted(COMPLETED_TAG, notificationId, finishedBuilder(notificationId).setContentText(context.getString(completionTextRes(kind))))
        ids.release(instanceId)
    }

    /** 작업 [instanceId]의 진행 알림을 취소한다. */
    override fun cancelNotification(instanceId: Int) {
        cancelProgress(instanceId)
        ids.release(instanceId)
    }

    /**
     * 남은 진행 알림의 작업을 실행하던 프로세스가 없어 알림을 지울 곳이 없으므로, 끝나지 않은 작업이 진행 중으로 보이거나 밀어서 지울 수 없는 채로 남지 않고 중단됐다고 알린다.
     * 같은 알림 id를 쓰므로 그 id의 클릭 intent도 앱만 여는 intent로 바뀐다. 프로세스가 죽은 뒤 다시 시작되기 전까지 남은 진행 알림은 정리하지 못한다(지원 범위 밖).
     */
    override fun interruptLeftoverProgress() {
        notificationManager.activeNotifications
            .filter { it.tag == PROGRESS_TAG }
            .forEach { leftover ->
                notificationManager.cancel(PROGRESS_TAG, leftover.id)
                val builder = finishedBuilder(leftover.id)
                    .setContentTitle(titleFor(operationTypeOf(leftover)))
                    .setContentText(context.getString(R.string.noti_operation_interrupted))
                notifyIfPermitted(COMPLETED_TAG, leftover.id, builder)
            }
    }

    /** 끝난 작업(완료·중단)의 알림에 공통인 설정을 담은 Builder를 만든다. 밀어서 지울 수 있고, 누르면 앱을 열고 알림을 지운다. */
    private fun finishedBuilder(notificationId: Int): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(icon)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildAppOnlyClickIntent(notificationId))
            .setAutoCancel(true)

    /** [notification] 진행 알림이 extras에 남긴 작업 종류. 남기지 않은 알림(작업 종류가 없거나 이전 버전이 띄운 알림)이면 null이다. */
    private fun operationTypeOf(notification: StatusBarNotification): FileOperationType? =
        FileOperationType.fromId(notification.notification.extras.getInt(EXTRA_ACTION_KEY, 0))

    /** 작업 [instanceId]의 진행 알림을 취소한다. */
    private fun cancelProgress(instanceId: Int) {
        notificationManager.cancel(PROGRESS_TAG, ids.idFor(instanceId))
    }

    private companion object {
        /** 파일 작업 진행 알림의 태그. 작업별 알림 id를 쓰는 알림들을 태그 없는 다른 알림과 구별한다. */
        const val PROGRESS_TAG = "file_operation"

        /** 끝난 파일 작업(완료·중단) 알림의 태그. 진행 알림과 다른 알림이 되도록 [PROGRESS_TAG]와 구별한다. */
        const val COMPLETED_TAG = "file_operation_completed"
    }
}

/**
 * 답을 기다리는 알림의 문구를 질문 종류로 고른다.
 * @param kind 작업이 묻는 질문의 종류
 * @return 문자열 리소스 id
 */
private fun awaitingAnswerTextRes(kind: QuestionKind): Int = when (kind) {
    QuestionKind.CONFLICT -> R.string.noti_write_conflict_awaiting
    QuestionKind.ARCHIVE_PASSWORD -> R.string.noti_archive_password_awaiting
}
