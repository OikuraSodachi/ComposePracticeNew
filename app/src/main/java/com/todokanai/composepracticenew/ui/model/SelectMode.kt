package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection

sealed interface SelectMode {

    data object Default : LocalSelectMode, RemoteSelectMode, PickerSelectMode

    data object MultiSelect : LocalSelectMode, RemoteSelectMode, PickerSelectMode

    sealed class LocalOperation(@StringRes override val labelRes: Int) : LocalSelectMode, SameStorageOperation {
        data object Copy : LocalOperation(R.string.btn_copy)
        data object Move : LocalOperation(R.string.btn_move)
        data object Unzip : LocalOperation(R.string.btn_unzip)
        data object UnzipHere : LocalOperation(R.string.btn_unzip_here)
    }

    data class Download(val pending: List<FileHolderItem>) : LocalTransferMode {
        @StringRes override val labelRes: Int = R.string.btn_download
    }

    data class ArchiveCopy(val selection: ArchiveEntrySelection<ArchiveEntryKey>) : LocalTransferMode {
        @StringRes override val labelRes: Int = R.string.btn_copy_here
    }

    data class Upload(val pending: List<FileHolderItem>) : RemoteSelectMode, TransferMode {
        @StringRes override val labelRes: Int = R.string.btn_upload_confirm
    }
}

sealed interface LocalSelectMode : SelectMode

sealed interface LocalTransferMode : LocalSelectMode, TransferMode

fun LocalSelectMode.clickActionOf(item: FileHolderItem): ItemClickAction = when (this) {
    SelectMode.Default -> ItemClickAction.OPEN
    SelectMode.MultiSelect -> ItemClickAction.TOGGLE
    is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy -> opensFolderOnly(item)
}

sealed interface RemoteSelectMode : SelectMode

fun RemoteSelectMode.clickActionOf(item: FileHolderItem): ItemClickAction = when (this) {
    SelectMode.MultiSelect -> ItemClickAction.TOGGLE
    SelectMode.Default, is SelectMode.Upload -> opensFolderOnly(item)
}

sealed interface PickerSelectMode : SelectMode

fun PickerSelectMode.clickActionOf(item: FileHolderItem): ItemClickAction = when (this) {
    SelectMode.Default -> if (item.isDirectory) ItemClickAction.OPEN else ItemClickAction.TOGGLE
    SelectMode.MultiSelect -> ItemClickAction.TOGGLE
}

val SelectMode.allowsPathBarNavigation: Boolean
    get() = when (this) {
        SelectMode.MultiSelect -> false
        SelectMode.Default, is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy, is SelectMode.Upload -> true
    }

private fun opensFolderOnly(item: FileHolderItem): ItemClickAction =
    if (item.isDirectory) ItemClickAction.OPEN else ItemClickAction.IGNORE

sealed interface ConfirmMode : SelectMode {
    @get:StringRes
    val labelRes: Int
}

sealed interface SameStorageOperation : ConfirmMode

sealed interface TransferMode : ConfirmMode
