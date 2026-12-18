package com.todokanai.composepracticenew.compose.listview

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

class LocalTransferActions(
    val onConfirmTransfer: () -> Unit,
    val onEnterUploadMode: () -> Unit,
)

class CompressActions(
    val folderOf: (List<FileHolderItem>) -> String?,
    val onCompress: (SubmittedSelection, folder: String, baseName: String, password: String?) -> Unit,
    val suggestBaseName: (List<FileHolderItem>) -> String,
    val validateName: (folder: String, baseName: String) -> Set<FileNameError>,
)

class RenameActions<T, I>(
    val onSubmitItem: () -> I?,
    val onRename: (I, newName: String) -> Unit,
    val validate: (T, String) -> Set<FileNameError>,
    val onConfirmOverwrite: () -> Unit,
    val onCancelOverwrite: () -> Unit,
)

class SelectionInfoActions(
    val summary: () -> SelectionSummary?,
    val onShow: (List<FileHolderItem>) -> Unit,
    val onDismiss: () -> Unit,
)
