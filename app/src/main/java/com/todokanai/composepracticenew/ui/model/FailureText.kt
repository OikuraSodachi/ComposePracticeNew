package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.RemoteStep

private const val MAX_LISTED_FAILURES = 3

private const val BYTES_PER_KB = 1024

fun failureTextOf(failure: IoResult.Failure, kind: OperationKind?): UiText? = when (kind) {
    is OperationKind.Instant -> instantFailureTextOf(failure, kind)
    is OperationKind.Tracked -> nonInstantFailureTextOf(failure, kind.type)
    null -> nonInstantFailureTextOf(failure, null)
}

private fun nonInstantFailureTextOf(failure: IoResult.Failure, operationType: FileOperationType?): UiText? = when (failure) {
    is IoResult.ItemFailed -> failure.reason?.let(::reasonTextOf)
    is IoResult.ConnectionLost -> reasonTextOf(failure.reason)
    is IoResult.PartiallyFailed ->
        partialFailureTextOf(UiText.Resource(partialFailureHeadingRes(operationType)), headingStepOf(operationType), failure)
}

private fun instantFailureTextOf(failure: IoResult.Failure, kind: OperationKind.Instant): UiText {
    val prefixRes = instantPrefixRes(kind.operation)
    val headingStep = instantStepOf(kind.operation)
    return when (failure) {
        is IoResult.ItemFailed -> namedFailureTextOf(prefixRes, headingStep, kind.name, failure.reason)
        is IoResult.ConnectionLost -> namedFailureTextOf(prefixRes, headingStep, kind.name, failure.reason)
        is IoResult.PartiallyFailed -> partialFailureTextOf(UiText.Resource(prefixRes), headingStep, failure)
    }
}

@StringRes
private fun instantPrefixRes(operation: InstantOperation): Int = when (operation) {
    InstantOperation.RENAME -> R.string.notice_failure_prefix_rename
    InstantOperation.MAKE_FOLDER -> R.string.notice_failure_prefix_make_folder
}

private fun instantStepOf(operation: InstantOperation): RemoteStep = when (operation) {
    InstantOperation.RENAME -> RemoteStep.RENAME
    InstantOperation.MAKE_FOLDER -> RemoteStep.MAKE_FOLDER
}

private fun reasonTextOf(reason: FailureReason): UiText = when (reason) {
    FailureReason.ProtectionRefused -> UiText.Resource(R.string.error_protection_refused)
    is FailureReason.IoFailed -> UiText.Raw(reason.detail)
    is FailureReason.FileSystemRefused -> fileSystemRefusedTextOf(reason)
    is FailureReason.FolderNotListed -> withLocation(UiText.Resource(listingRefusalRes(reason.kind)), reason.location)
    is FailureReason.NotEnoughSpace ->
        UiText.Resource(R.string.failure_not_enough_space, listOf(reason.neededBytes / BYTES_PER_KB, reason.freeBytes / BYTES_PER_KB))
    FailureReason.NoFreeSpace -> UiText.Resource(R.string.failure_no_free_space)
    is FailureReason.UnsupportedLink -> withLocation(UiText.Resource(R.string.failure_unsupported_link), reason.location)
    FailureReason.UnsafeArchiveEntryPath -> UiText.Resource(R.string.failure_unsafe_archive_entry_path)
    FailureReason.ArchiveFolderEntryHasContent -> UiText.Resource(R.string.failure_archive_folder_entry_has_content)
    is FailureReason.UnsupportedArchiveFormat -> UiText.Resource(R.string.failure_unsupported_archive_format, listOf(reason.name))
    is FailureReason.MissingArchiveVolume -> UiText.Resource(R.string.failure_missing_archive_volume, listOf(reason.archiveName, reason.volumeName))
    is FailureReason.UnreadableArchive -> UiText.Resource(R.string.failure_unreadable_archive, listOf(reason.name))
    is FailureReason.CreatedArchiveNotReopenable -> UiText.Resource(R.string.failure_created_archive_not_reopenable, listOf(reason.name))
    is FailureReason.UnsupportedArchiveCompression -> UiText.Resource(R.string.failure_unsupported_archive_compression, listOf(reason.name))
    FailureReason.ArchiveLibraryUnavailable -> UiText.Resource(R.string.failure_archive_library_unavailable)
    is FailureReason.ArchiveChangedWhileReading -> UiText.Resource(R.string.failure_archive_changed_while_reading, listOf(reason.name))
    is FailureReason.ArchiveChangedSinceViewed -> UiText.Resource(R.string.failure_archive_changed_since_viewed, listOf(reason.name))
    is FailureReason.ArchiveNotModifiable -> UiText.Resource(R.string.failure_archive_not_modifiable, listOf(reason.name))
    is FailureReason.ArchiveEntryPathTooLong -> UiText.Resource(R.string.failure_archive_entry_path_too_long, listOf(reason.limitBytes, reason.entryPath))
    is FailureReason.ArchiveEntryNameEncodingUnsupported -> UiText.Resource(R.string.failure_archive_entry_name_encoding_unsupported, listOf(reason.name))
    is FailureReason.ArchiveAddedIntoItself -> UiText.Resource(R.string.failure_archive_added_into_itself, listOf(reason.name))
    FailureReason.ArchiveEntryNameUnreadable -> UiText.Resource(R.string.failure_archive_entry_name_unreadable)
    is FailureReason.ArchiveEntryPasswordMismatch -> UiText.Resource(R.string.failure_archive_entry_password_mismatch, listOf(reason.entryName))
    FailureReason.ArchivePasswordUnverifiable -> UiText.Resource(R.string.failure_archive_password_unverifiable)
    is FailureReason.UnreadableArchiveEntry -> reason.entryName
        ?.let { UiText.Resource(R.string.failure_unreadable_archive_entry, listOf(it, reason.result)) }
        ?: UiText.Resource(R.string.failure_unreadable_archive_entry_unnamed, listOf(reason.result))
    FailureReason.NothingToCompress -> UiText.Resource(R.string.failure_nothing_to_compress)
    FailureReason.FileNameEndsWithBackslash -> UiText.Resource(R.string.failure_file_name_ends_with_backslash)
    is FailureReason.NameTaken -> UiText.Resource(R.string.failure_name_taken, listOf(reason.name))
    is FailureReason.KindConflict -> UiText.Resource(R.string.failure_kind_conflict, listOf(reason.location))
    is FailureReason.MergedSourceNotRemoved ->
        withCause(UiText.Resource(R.string.failure_merged_source_not_removed, listOf(reason.name)), headingStep = null, reason.removal)
    is FailureReason.LeftoverNotRemoved -> leftoverNotRemovedTextOf(reason, headingStep = null)
    is FailureReason.ServerRefused -> serverRefusedTextOf(reason)
    is FailureReason.RemoteStepFailed -> remoteStepTextOf(reason.step, reasonTextOf(reason.cause))
    is FailureReason.TransferUnconfirmed -> UiText.Resource(R.string.failure_transfer_unconfirmed, listOf(reason.reply))
    is FailureReason.TransferFailed -> transferFailedTextOf(reason)
    is FailureReason.DataConnectionFailed -> UiText.Resource(R.string.failure_data_connection, listOf(reason.detail))
    FailureReason.NotConnected -> UiText.Resource(R.string.failure_not_connected)
    FailureReason.ConnectionClosed -> UiText.Resource(R.string.failure_connection_closed)
    is FailureReason.NoResponse -> UiText.Resource(R.string.failure_no_response, listOf(reason.detail))
    FailureReason.ListingFormatUnknown -> UiText.Resource(R.string.failure_listing_format_unknown)
    is FailureReason.ListingEntryFailure ->
        UiText.Resource(R.string.failure_with_received_line, listOf(UiText.Resource(lineFreeTextResOf(reason)), reason.line))
    is FailureReason.UnencodableText -> UiText.Resource(R.string.failure_unencodable_text, listOf(reason.encoding))
    is FailureReason.TooManyEntries ->
        withCycleNote(UiText.Resource(R.string.failure_too_many_entries, listOf(reason.path)), reason.cycleUndecidable)
    is FailureReason.FolderCycle -> UiText.Resource(R.string.failure_folder_cycle, listOf(reason.path))
    is FailureReason.PathTooLong ->
        withCycleNote(UiText.Resource(R.string.failure_path_too_long, listOf(reason.limitBytes, reason.path)), reason.cycleUndecidable)
    FailureReason.Unexpected -> UiText.Resource(R.string.failure_unexpected)
}

private fun fileSystemRefusedTextOf(reason: FailureReason.FileSystemRefused): UiText {
    val kind = when (val refusal = reason.kind) {
        FileSystemRefusal.AlreadyExists -> UiText.Resource(R.string.failure_fs_already_exists)
        FileSystemRefusal.AccessDenied -> UiText.Resource(R.string.failure_fs_access_denied)
        FileSystemRefusal.NotFound -> UiText.Resource(R.string.failure_fs_not_found)
        FileSystemRefusal.NotEmpty -> UiText.Resource(R.string.failure_fs_not_empty)
        FileSystemRefusal.NotFolder -> UiText.Resource(R.string.failure_fs_not_folder)
        is FileSystemRefusal.Reported -> UiText.Raw(refusal.detail)
        is FileSystemRefusal.Other -> UiText.Resource(R.string.failure_fs_other, listOf(refusal.exceptionName))
    }
    return reason.target?.let { UiText.Resource(R.string.failure_at, listOf(it, kind)) } ?: kind
}

@StringRes
private fun listingRefusalRes(kind: ListingRefusal): Int = when (kind) {
    ListingRefusal.NOT_FOLDER -> R.string.failure_listing_not_folder
    ListingRefusal.ACCESS_DENIED -> R.string.failure_listing_access_denied
    ListingRefusal.NOT_FOUND -> R.string.failure_listing_not_found
}

private fun transferFailedTextOf(reason: FailureReason.TransferFailed): UiText {
    val cause = reason.detail?.let { UiText.Raw(it) } ?: UiText.Resource(R.string.failure_transfer_failed)
    return reason.reply?.let { UiText.Resource(R.string.failure_with_server_reply, listOf(cause, it)) } ?: cause
}

private fun serverRefusedTextOf(reason: FailureReason.ServerRefused): UiText = remoteStepTextOf(reason.step, serverReplyTextOf(reason))

private fun serverReplyTextOf(reason: FailureReason.ServerRefused): UiText =
    if (reason.mayHaveHiddenEntries) UiText.Resource(R.string.failure_hidden_entries_note, listOf(reason.reply)) else UiText.Raw(reason.reply)

private fun causeTextOf(cause: FailureReason, headingStep: RemoteStep?): UiText = when {
    cause is FailureReason.ServerRefused && cause.step == headingStep -> serverReplyTextOf(cause)
    cause is FailureReason.RemoteStepFailed && cause.step == headingStep -> reasonTextOf(cause.cause)
    cause is FailureReason.LeftoverNotRemoved -> leftoverNotRemovedTextOf(cause, headingStep)
    else -> reasonTextOf(cause)
}

private fun leftoverNotRemovedTextOf(reason: FailureReason.LeftoverNotRemoved, headingStep: RemoteStep?): UiText =
    leftoverTextOf(reasonOrUnknownTextOf(reason.cause, headingStep), reasonOrUnknownTextOf(reason.removal, headingStep = null))

private fun leftoverTextOf(cause: UiText, removal: UiText): UiText =
    UiText.Resource(R.string.failure_leftover_not_removed, listOf(cause, removal))

internal fun failureReasonTextOf(reason: FailureReason?): UiText = reasonOrUnknownTextOf(reason, headingStep = null)

private fun remoteStepTextOf(step: RemoteStep, cause: UiText): UiText =
    UiText.Resource(R.string.failure_remote_step, listOf(UiText.Resource(remoteStepRes(step)), cause))

@StringRes
private fun remoteStepRes(step: RemoteStep): Int = when (step) {
    RemoteStep.OPEN_FOLDER -> R.string.remote_step_open_folder
    RemoteStep.LIST_FOLDER -> R.string.remote_step_list_folder
    RemoteStep.RENAME -> R.string.remote_step_rename
    RemoteStep.DELETE_FILE -> R.string.remote_step_delete_file
    RemoteStep.MAKE_FOLDER -> R.string.remote_step_make_folder
    RemoteStep.REMOVE_FOLDER -> R.string.remote_step_remove_folder
    RemoteStep.DOWNLOAD -> R.string.remote_step_download
    RemoteStep.UPLOAD -> R.string.remote_step_upload
    RemoteStep.PREPARE_TRANSFER -> R.string.remote_step_prepare_transfer
    RemoteStep.OPEN_SESSION -> R.string.remote_step_open_session
}

private fun withLocation(text: UiText, location: String?): UiText =
    location?.let { UiText.Resource(R.string.failure_with_cause, listOf(text, it)) } ?: text

@StringRes
private fun lineFreeTextResOf(reason: FailureReason.ListingEntryFailure): Int = when (reason) {
    is FailureReason.UnreadableListingEntry -> R.string.failure_unreadable_listing_entry
    is FailureReason.UndecodableListingEntry -> R.string.failure_undecodable_listing_entry
    is FailureReason.UnusableListingEntryName -> R.string.failure_unusable_listing_entry_name
    is FailureReason.DuplicatedListingEntry -> R.string.failure_duplicated_listing_entry
}

private fun withCycleNote(text: UiText, cycleUndecidable: Boolean): UiText =
    if (cycleUndecidable) UiText.Resource(R.string.failure_cycle_undecidable, listOf(text)) else text

private fun namedFailureTextOf(@StringRes prefixRes: Int, headingStep: RemoteStep, name: String, cause: FailureReason?): UiText =
    withCause(UiText.Resource(R.string.failure_at, listOf(UiText.Resource(prefixRes), name)), headingStep, cause)

private fun withCause(text: UiText, headingStep: RemoteStep?, cause: FailureReason?): UiText =
    cause?.let { UiText.Resource(R.string.failure_with_cause, listOf(text, causeTextOf(it, headingStep))) } ?: text

private fun partialFailureTextOf(heading: UiText, headingStep: RemoteStep?, partial: IoResult.PartiallyFailed): UiText {
    val failures = partial.failures
    if (failures.size == 1) {
        val failure = failures.single()
        val located = if (failure.path.isEmpty()) heading else UiText.Resource(R.string.failure_at, listOf(heading, failure.path))
        return withCause(located, headingStep, failure.reason)
    }
    val causes = failures.map { locatedCauseOf(it.reason, it.path, headingStep) }
    val places = failures.zip(causes) { failure, cause -> cause.location ?: UiText.Raw(failure.path) }
    return UiText.Resource(
        R.string.failure_partial_multiple,
        listOf(heading, failures.size, causeSummaryOf(causes.map(LocatedCause::text)), listedPlacesOf(places))
    )
}

private fun causeSummaryOf(causes: List<UiText>): UiText {
    val countsByCause = causes.groupingBy { it }.eachCount()
    val (topCause, topCount) = countsByCause.entries.maxBy { it.value }
    if (countsByCause.size == 1) return topCause
    return UiText.Resource(
        R.string.failure_reason_summary_mixed,
        listOf(topCause, topCount, countsByCause.size - 1, causes.size - topCount)
    )
}

private class LocatedCause(val text: UiText, val location: UiText?)

private fun locatedCauseOf(reason: FailureReason?, failurePath: String, headingStep: RemoteStep?): LocatedCause = when (reason) {
    is FailureReason.FileSystemRefused -> LocatedCause(reasonTextOf(reason.copy(target = null)), location = null)
    is FailureReason.FolderNotListed -> LocatedCause(reasonTextOf(reason.copy(location = null)), reason.location?.let(UiText::Raw))
    is FailureReason.UnsupportedLink -> LocatedCause(reasonTextOf(reason.copy(location = null)), reason.location?.let(UiText::Raw))
    is FailureReason.ListingEntryFailure -> LocatedCause(
        UiText.Resource(lineFreeTextResOf(reason)),
        UiText.Resource(R.string.failure_with_received_line, listOf(failurePath, reason.line))
    )
    is FailureReason.FolderTreeRefused -> LocatedCause(pathFreeTextOf(reason), UiText.Raw(reason.path))
    is FailureReason.MergedSourceNotRemoved -> {
        val text = UiText.Resource(R.string.failure_merged_source_not_removed_without_name)
        val removal = reason.removal?.let { locatedCauseOf(it, failurePath, headingStep = null) }
        LocatedCause(
            removal?.let { UiText.Resource(R.string.failure_with_cause, listOf(text, it.text)) } ?: text,
            removal?.location
        )
    }
    is FailureReason.LeftoverNotRemoved -> {
        val cause = locatedCauseOf(reason.cause, failurePath, headingStep)
        val removal = locatedCauseOf(reason.removal, failurePath, headingStep = null)
        LocatedCause(leftoverTextOf(cause.text, removal.text), cause.location ?: removal.location)
    }
    is FailureReason.RemoteStepFailed -> {
        val cause = locatedCauseOf(reason.cause, failurePath, headingStep = null)
        LocatedCause(if (reason.step == headingStep) cause.text else remoteStepTextOf(reason.step, cause.text), cause.location)
    }
    FailureReason.ProtectionRefused,
    is FailureReason.IoFailed,
    is FailureReason.NotEnoughSpace,
    FailureReason.NoFreeSpace,
    FailureReason.UnsafeArchiveEntryPath,
    FailureReason.ArchiveFolderEntryHasContent,
    is FailureReason.UnsupportedArchiveFormat,
    is FailureReason.MissingArchiveVolume,
    is FailureReason.UnreadableArchive,
    is FailureReason.UnsupportedArchiveCompression,
    is FailureReason.CreatedArchiveNotReopenable,
    FailureReason.ArchiveLibraryUnavailable,
    is FailureReason.ArchiveChangedWhileReading,
    is FailureReason.ArchiveChangedSinceViewed,
    is FailureReason.ArchiveNotModifiable,
    is FailureReason.ArchiveEntryPathTooLong,
    is FailureReason.ArchiveEntryNameEncodingUnsupported,
    is FailureReason.ArchiveAddedIntoItself,
    FailureReason.ArchiveEntryNameUnreadable,
    is FailureReason.ArchiveEntryPasswordMismatch,
    FailureReason.ArchivePasswordUnverifiable,
    is FailureReason.UnreadableArchiveEntry,
    FailureReason.NothingToCompress,
    FailureReason.FileNameEndsWithBackslash,
    is FailureReason.NameTaken,
    is FailureReason.KindConflict,
    is FailureReason.ServerRefused,
    is FailureReason.TransferUnconfirmed,
    is FailureReason.TransferFailed,
    is FailureReason.DataConnectionFailed,
    FailureReason.NotConnected,
    FailureReason.ConnectionClosed,
    is FailureReason.NoResponse,
    FailureReason.ListingFormatUnknown,
    is FailureReason.UnencodableText,
    FailureReason.Unexpected,
    null -> LocatedCause(reasonOrUnknownTextOf(reason, headingStep), location = null)
}

private fun pathFreeTextOf(reason: FailureReason.FolderTreeRefused): UiText = when (reason) {
    is FailureReason.TooManyEntries ->
        withCycleNote(UiText.Resource(R.string.failure_too_many_entries_without_path), reason.cycleUndecidable)
    is FailureReason.FolderCycle -> UiText.Resource(R.string.failure_folder_cycle_without_path)
    is FailureReason.PathTooLong ->
        withCycleNote(UiText.Resource(R.string.failure_path_too_long_without_path, listOf(reason.limitBytes)), reason.cycleUndecidable)
}

private fun reasonOrUnknownTextOf(reason: FailureReason?, headingStep: RemoteStep?): UiText =
    reason?.let { causeTextOf(it, headingStep) } ?: UiText.Resource(R.string.failure_reason_unknown)

private fun listedPlacesOf(places: List<UiText>): UiText {
    val listed = UiText.Listed(places.take(MAX_LISTED_FAILURES))
    val omitted = places.size - MAX_LISTED_FAILURES
    return if (omitted > 0) UiText.Resource(R.string.failure_listed_paths_omitted, listOf(listed, omitted)) else listed
}

@StringRes
private fun partialFailureHeadingRes(operationType: FileOperationType?): Int = when (operationType) {
    FileOperationType.COPY, FileOperationType.ARCHIVE_COPY -> R.string.failure_partial_heading_copy
    FileOperationType.MOVE -> R.string.failure_partial_heading_move
    FileOperationType.DELETE, FileOperationType.REMOTE_DELETE -> R.string.failure_partial_heading_delete
    FileOperationType.COMPRESS -> R.string.failure_partial_heading_compress
    FileOperationType.ARCHIVE_ADD -> R.string.failure_partial_heading_add_to_archive
    FileOperationType.ARCHIVE_RENAME -> R.string.failure_partial_heading_rename_in_archive
    FileOperationType.ARCHIVE_DELETE -> R.string.failure_partial_heading_delete_in_archive
    FileOperationType.ARCHIVE_MOVE -> R.string.failure_partial_heading_move_in_archive
    FileOperationType.UNZIP -> R.string.failure_partial_heading_unzip
    FileOperationType.DOWNLOAD -> R.string.failure_partial_heading_download
    FileOperationType.UPLOAD -> R.string.failure_partial_heading_upload
    null -> R.string.failure_partial_heading_generic
}

private fun headingStepOf(operationType: FileOperationType?): RemoteStep? = when (operationType) {
    FileOperationType.DOWNLOAD -> RemoteStep.DOWNLOAD
    FileOperationType.UPLOAD -> RemoteStep.UPLOAD
    FileOperationType.COPY, FileOperationType.MOVE, FileOperationType.DELETE, FileOperationType.REMOTE_DELETE, FileOperationType.COMPRESS, FileOperationType.UNZIP, FileOperationType.ARCHIVE_COPY, FileOperationType.ARCHIVE_ADD, FileOperationType.ARCHIVE_RENAME, FileOperationType.ARCHIVE_DELETE, FileOperationType.ARCHIVE_MOVE, null -> null
}
