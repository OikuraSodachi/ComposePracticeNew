package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.todokanai.composepracticenew.compose.dialog.RenameConflictDialog
import com.todokanai.composepracticenew.compose.dialog.RenameDialog
import com.todokanai.composepracticenew.ui.model.PendingRename

@Composable
fun <T, I> SelectionRenameDialogs(
    openId: Long,
    selectedList: List<T>,
    isOpen: Boolean,
    onDismiss: () -> Unit,
    nameOf: (T) -> String,
    isDirectoryOf: (T) -> Boolean,
    rename: RenameActions<T, I>,
    pendingRename: PendingRename?,
) {
    key(openId) {
        selectedList.singleOrNull()?.takeIf { isOpen }?.let { target ->
            RenameDialog(
                currentName = nameOf(target),
                isDirectory = isDirectoryOf(target),
                onConfirm = { name -> rename.onSubmitItem()?.let { rename.onRename(it, name) } },
                onDismiss = onDismiss,
                validate = { name -> rename.validate(target, name) }
            )
        }
    }
    pendingRename?.let { pending ->
        RenameConflictDialog(
            pending = pending,
            onConfirm = rename.onConfirmOverwrite,
            onDismiss = rename.onCancelOverwrite
        )
    }
}
