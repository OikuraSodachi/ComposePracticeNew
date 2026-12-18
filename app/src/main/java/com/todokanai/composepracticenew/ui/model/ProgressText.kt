package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType

fun phaseTextOf(phase: IndeterminatePhaseModel): UiText = when (phase) {
    is IndeterminatePhaseModel.Preparing -> UiText.Resource(R.string.progress_preparing, listOf(phase.foundEntries))
    is IndeterminatePhaseModel.CheckingPassword -> UiText.Resource(R.string.progress_checking_password)
}

fun knownPartTextOf(progress: Int): UiText = UiText.Resource(R.string.progress_known_part, listOf(progress))

fun unknownFilesTextOf(knownSize: KnownSizeProgressModel, operationType: FileOperationType): UiText =
    UiText.Resource(unknownFilesTextRes(operationType), listOf(knownSize.unknownFileCount, knownSize.unknownWrittenSize))

@StringRes
private fun unknownFilesTextRes(operationType: FileOperationType): Int = when (operationType) {
    FileOperationType.DOWNLOAD -> R.string.progress_unknown_files_received
    FileOperationType.UPLOAD -> R.string.progress_unknown_files_sent
    FileOperationType.COPY, FileOperationType.MOVE, FileOperationType.DELETE, FileOperationType.REMOTE_DELETE,
    FileOperationType.COMPRESS, FileOperationType.UNZIP, FileOperationType.ARCHIVE_COPY, FileOperationType.ARCHIVE_ADD, FileOperationType.ARCHIVE_RENAME, FileOperationType.ARCHIVE_DELETE, FileOperationType.ARCHIVE_MOVE -> R.string.progress_unknown_files_processed
}
