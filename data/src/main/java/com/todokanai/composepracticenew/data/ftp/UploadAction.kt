package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LocalTreeEntryKind
import com.todokanai.composepracticenew.model.FailureReason

internal sealed interface UploadAction {
    data object CreateDirectory : UploadAction

    data object UploadFile : UploadAction

    data class Skip(val reason: FailureReason) : UploadAction
}

internal fun uploadActionOf(kind: LocalTreeEntryKind): UploadAction = when (kind) {
    LocalTreeEntryKind.Directory -> UploadAction.CreateDirectory
    LocalTreeEntryKind.RegularFile -> UploadAction.UploadFile
    LocalTreeEntryKind.Link -> UploadAction.Skip(FailureReason.UnsupportedLink())
    is LocalTreeEntryKind.UnlistedDirectory -> UploadAction.Skip(kind.reason())
}
