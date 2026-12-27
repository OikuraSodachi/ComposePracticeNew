package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.DurationUnit

fun phaseTextOf(phase: IndeterminatePhaseModel): UiText = when (phase) {
    is IndeterminatePhaseModel.Preparing -> UiText.Resource(R.string.progress_preparing, listOf(phase.foundEntries))
    is IndeterminatePhaseModel.CheckingPassword -> UiText.Resource(R.string.progress_checking_password)
}

fun knownPartTextOf(progress: Int): UiText = UiText.Resource(R.string.progress_known_part, listOf(progress))

fun unknownFilesTextOf(knownSize: KnownSizeProgressModel, operationType: FileOperationType): UiText =
    UiText.Resource(unknownFilesTextRes(operationType), listOf(knownSize.unknownFileCount, knownSize.unknownWrittenSize))

fun remainingTimeTextOf(remaining: Duration): UiText {
    val seconds = remaining.roundedUpTo(SECONDS_STEP, DurationUnit.SECONDS)
    if (seconds < 60) return UiText.Resource(R.string.progress_remaining_seconds, listOf(seconds))
    val totalMinutes = remaining.roundedUpTo(1, DurationUnit.MINUTES)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> UiText.Resource(R.string.progress_remaining_minutes, listOf(minutes))
        hours >= 24 -> UiText.Resource(R.string.progress_remaining_over_a_day)
        minutes == 0 -> UiText.Resource(R.string.progress_remaining_hours, listOf(hours))
        else -> UiText.Resource(R.string.progress_remaining_hours_minutes, listOf(hours, minutes))
    }
}

private const val SECONDS_STEP = 5

private fun Duration.roundedUpTo(step: Int, unit: DurationUnit): Int = ceil(toDouble(unit) / step).toInt().coerceIn(1, Int.MAX_VALUE / step) * step

@StringRes
private fun unknownFilesTextRes(operationType: FileOperationType): Int = when (operationType) {
    FileOperationType.DOWNLOAD -> R.string.progress_unknown_files_received
    FileOperationType.UPLOAD -> R.string.progress_unknown_files_sent
    FileOperationType.COPY, FileOperationType.MOVE, FileOperationType.DELETE, FileOperationType.REMOTE_DELETE,
    FileOperationType.COMPRESS, FileOperationType.UNZIP, FileOperationType.ARCHIVE_COPY, FileOperationType.ARCHIVE_ADD, FileOperationType.ARCHIVE_RENAME, FileOperationType.ARCHIVE_DELETE, FileOperationType.ARCHIVE_MOVE -> R.string.progress_unknown_files_processed
}
