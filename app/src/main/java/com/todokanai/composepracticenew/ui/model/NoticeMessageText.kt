package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.LeftoverCause
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OpenFailure
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.RelocateOperation

fun noticeTextOf(message: NoticeMessage): UiText = when (message) {
    is NoticeMessage.Completed -> UiText.Resource(completionTextRes(message.kind))
    is NoticeMessage.Cancelled -> cancelledTextOf(message.kind)
    is NoticeMessage.OperationFailed -> failureTextOf(message.failure, message.kind) ?: UiText.Resource(R.string.notice_unknown_failure)
    is NoticeMessage.UnansweredQuestion -> UiText.Resource(
        unansweredQuestionRes(message.kind),
        listOf(
            UiText.Resource(operationNameRes(message.operationType)),
            message.name,
            message.waitHours,
            UiText.Resource(stoppedRemainderRes(message.operationType))
        )
    )
    is NoticeMessage.InvalidName -> UiText.Resource(R.string.notice_invalid_name, listOf(UiText.Resource(namingPrefixRes(message.operation)), message.name))
    is NoticeMessage.DestinationInsideSource ->
        UiText.Resource(R.string.notice_destination_inside_source, listOf(UiText.Resource(relocatePrefixRes(message.operation)), message.sourceName))
    is NoticeMessage.SameDestination -> UiText.Resource(R.string.notice_same_destination, listOf(UiText.Resource(relocatePrefixRes(message.operation))))
    is NoticeMessage.UnsupportedArchiveFormat -> UiText.Resource(R.string.notice_unsupported_archive_format, listOf(message.extension))
    is NoticeMessage.OpenFailed -> UiText.Resource(openFailureRes(message.reason), listOf(message.name))
    NoticeMessage.DestinationUnverified -> UiText.Resource(R.string.error_destination_unverified)
    NoticeMessage.NoRemoteSession -> UiText.Resource(R.string.notice_no_remote_session)
    NoticeMessage.AllFilesAccessSettingsUnavailable -> UiText.Resource(R.string.notice_all_files_access_settings_unavailable)
    NoticeMessage.NotificationSettingsUnavailable -> UiText.Resource(R.string.notice_notification_settings_unavailable)
    is NoticeMessage.FolderUnreadable -> UiText.Resource(
        R.string.notice_folder_unreadable,
        listOf(message.name, failureTextOf(message.failure, kind = null) ?: UiText.Resource(R.string.failure_reason_unknown))
    )
    is NoticeMessage.Leftover -> leftoverTextOf(message.path, message.cause)
}

@StringRes
fun completionTextRes(kind: OperationKind): Int = when (kind) {
    is OperationKind.Tracked -> when (kind.type) {
        FileOperationType.MOVE, FileOperationType.ARCHIVE_MOVE -> R.string.noti_move_complete
        FileOperationType.DELETE, FileOperationType.REMOTE_DELETE, FileOperationType.ARCHIVE_DELETE -> R.string.noti_delete_complete
        FileOperationType.DOWNLOAD -> R.string.noti_download_complete
        FileOperationType.UPLOAD -> R.string.noti_upload_complete
        FileOperationType.COPY, FileOperationType.COMPRESS, FileOperationType.UNZIP, FileOperationType.ARCHIVE_COPY, FileOperationType.ARCHIVE_ADD,
        FileOperationType.ARCHIVE_RENAME -> R.string.noti_complete
    }
    is OperationKind.Instant -> R.string.noti_complete
}

private fun cancelledTextOf(kind: OperationKind): UiText = when (kind) {
    is OperationKind.Tracked ->
        UiText.Resource(R.string.notice_cancelled, listOf(UiText.Resource(operationNameRes(kind.type)), UiText.Resource(stoppedRemainderRes(kind.type))))
    is OperationKind.Instant -> UiText.Resource(R.string.notice_cancelled_instant)
}

@StringRes
private fun operationNameRes(operationType: FileOperationType): Int = when (operationType) {
    FileOperationType.COPY, FileOperationType.ARCHIVE_COPY -> R.string.op_name_copy
    FileOperationType.MOVE -> R.string.op_name_move
    FileOperationType.DELETE, FileOperationType.REMOTE_DELETE -> R.string.op_name_delete
    FileOperationType.COMPRESS -> R.string.op_name_compress
    FileOperationType.ARCHIVE_ADD -> R.string.op_name_add_to_archive
    FileOperationType.ARCHIVE_RENAME -> R.string.op_name_rename_in_archive
    FileOperationType.ARCHIVE_DELETE -> R.string.op_name_delete_in_archive
    FileOperationType.ARCHIVE_MOVE -> R.string.op_name_move_in_archive
    FileOperationType.UNZIP -> R.string.op_name_unzip
    FileOperationType.DOWNLOAD -> R.string.op_name_download
    FileOperationType.UPLOAD -> R.string.op_name_upload
}

@StringRes
private fun stoppedRemainderRes(operationType: FileOperationType): Int = when (operationType) {
    FileOperationType.COPY, FileOperationType.ARCHIVE_COPY -> R.string.notice_remainder_copy
    FileOperationType.MOVE -> R.string.notice_remainder_move
    FileOperationType.DELETE, FileOperationType.REMOTE_DELETE -> R.string.notice_remainder_delete
    FileOperationType.COMPRESS -> R.string.notice_remainder_compress
    FileOperationType.ARCHIVE_ADD, FileOperationType.ARCHIVE_RENAME, FileOperationType.ARCHIVE_DELETE, FileOperationType.ARCHIVE_MOVE -> R.string.notice_remainder_archive_unchanged
    FileOperationType.UNZIP -> R.string.notice_remainder_unzip
    FileOperationType.DOWNLOAD -> R.string.notice_remainder_download
    FileOperationType.UPLOAD -> R.string.notice_remainder_upload
}

@StringRes
private fun namingPrefixRes(operation: NamingOperation): Int = when (operation) {
    NamingOperation.RENAME -> R.string.notice_failure_prefix_rename
    NamingOperation.MAKE_FOLDER -> R.string.notice_failure_prefix_make_folder
    NamingOperation.COMPRESS -> R.string.notice_failure_prefix_compress
}

@StringRes
private fun relocatePrefixRes(operation: RelocateOperation): Int = when (operation) {
    RelocateOperation.COPY -> R.string.notice_failure_prefix_copy
    RelocateOperation.MOVE -> R.string.notice_failure_prefix_move
}

@StringRes
private fun openFailureRes(reason: OpenFailure): Int = when (reason) {
    OpenFailure.UNKNOWN_TYPE -> R.string.notice_open_unknown_type
    OpenFailure.NO_HANDLER -> R.string.notice_open_no_handler
    OpenFailure.REFUSED -> R.string.notice_open_refused
}

private fun leftoverTextOf(path: String, cause: LeftoverCause): UiText = when (cause) {
    is LeftoverCause.LocalRemovalFailed -> UiText.Resource(R.string.notice_leftover_local, listOf(path, failureReasonTextOf(cause.reason)))
    is LeftoverCause.Refused ->
        UiText.Resource(R.string.notice_leftover_upload, listOf(path, UiText.Resource(R.string.notice_leftover_refused, listOf(cause.reply))))
    LeftoverCause.SessionEnded -> UiText.Resource(R.string.notice_leftover_upload, listOf(path, UiText.Resource(R.string.notice_leftover_session_ended)))
}

private fun unansweredQuestionRes(kind: QuestionKind): Int = when (kind) {
    QuestionKind.CONFLICT -> R.string.notice_unanswered_conflict
    QuestionKind.ARCHIVE_PASSWORD -> R.string.notice_unanswered_archive_password
}
