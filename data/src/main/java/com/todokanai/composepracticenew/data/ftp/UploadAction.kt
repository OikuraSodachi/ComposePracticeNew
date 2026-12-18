package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LocalTreeEntryKind
import com.todokanai.composepracticenew.model.FailureReason

internal sealed interface UploadAction {
    data object CreateDirectory : UploadAction

    data object UploadFile : UploadAction

    data class Skip(val reason: FailureReason) : UploadAction
}

internal fun uploadActionOf(kind: LocalTreeEntryKind): UploadAction = when (kind) {
    LocalTreeEntryKind.DIRECTORY -> UploadAction.CreateDirectory
    LocalTreeEntryKind.FILE -> UploadAction.UploadFile
    LocalTreeEntryKind.LINK -> UploadAction.Skip(FailureReason.UnsupportedLink())
    LocalTreeEntryKind.UNLISTED_DIRECTORY -> UploadAction.Skip(FailureReason.FolderUnreadable())
}
