package com.todokanai.composepracticenew.compose.dialog

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.ConfirmCancelDialog
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.ui.model.PendingRename

@Composable
fun RenameConflictDialog(
    pending: PendingRename,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmCancelDialog(
        modifier = Modifier,
        title = stringResource(R.string.dialog_rename_conflict_title),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmText = stringResource(confirmTextRes(pending.overwrite))
    ) {
        Text(renameConflictMessage(pending))
    }
}

@StringRes
private fun confirmTextRes(overwrite: RenameOverwrite): Int = when (overwrite) {
    RenameOverwrite.MERGE_FOLDER -> R.string.btn_merge
    RenameOverwrite.REPLACE_FILE, RenameOverwrite.STORAGE_DEFINED -> R.string.btn_overwrite
}

@Composable
private fun renameConflictMessage(pending: PendingRename): String = when (pending.overwrite) {
    RenameOverwrite.STORAGE_DEFINED -> stringResource(R.string.dialog_rename_conflict_remote, pending.newName)
    RenameOverwrite.MERGE_FOLDER -> stringResource(R.string.dialog_rename_conflict_folder, pending.newName)
    RenameOverwrite.REPLACE_FILE -> stringResource(R.string.dialog_rename_conflict_file, pending.newName)
}

@Preview
@Composable
private fun RenameConflictDialogPreview() {
    RenameConflictDialog(
        pending = PendingRename(
            newName = "b",
            overwrite = RenameOverwrite.MERGE_FOLDER
        ),
        onConfirm = {},
        onDismiss = {}
    )
}
