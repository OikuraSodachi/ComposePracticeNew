package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType

@StringRes
fun operationLabelRes(type: FileOperationType?): Int = when (type) {
    FileOperationType.COPY, FileOperationType.ARCHIVE_COPY -> R.string.progress_copying
    FileOperationType.MOVE -> R.string.progress_moving
    FileOperationType.DELETE, FileOperationType.REMOTE_DELETE -> R.string.progress_deleting
    FileOperationType.COMPRESS -> R.string.progress_compressing
    FileOperationType.ARCHIVE_ADD -> R.string.progress_adding_to_archive
    FileOperationType.ARCHIVE_RENAME -> R.string.progress_renaming_in_archive
    FileOperationType.ARCHIVE_DELETE -> R.string.progress_deleting_in_archive
    FileOperationType.ARCHIVE_MOVE -> R.string.progress_moving_in_archive
    FileOperationType.UNZIP -> R.string.progress_unzipping
    FileOperationType.DOWNLOAD -> R.string.progress_downloading
    FileOperationType.UPLOAD -> R.string.progress_uploading
    null -> R.string.progress_processing
}
