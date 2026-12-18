package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict

@Composable
fun FileConflictDialog(
    conflictingFiles: List<FileHolderItem>,
    collisions: List<NameCollisionGroup>,
    canSkip: Boolean,
    onOverwrite: () -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.dialog_file_conflict_title)) },
        text = {
            Column {
                if (conflictingFiles.isNotEmpty()) {
                    Text(stringResource(R.string.dialog_file_conflict_message))
                    Spacer(Modifier.height(8.dp))
                    conflictingFiles.forEach { Text("• ${it.name}") }
                }
                if (collisions.isNotEmpty()) {
                    if (conflictingFiles.isNotEmpty()) Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.dialog_name_collision_message))
                    Spacer(Modifier.height(8.dp))
                    collisions.forEach { Text("• ${collisionLine(it)}") }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOverwrite) {
                Text(stringResource(if (conflictingFiles.isNotEmpty()) R.string.btn_overwrite else R.string.btn_continue))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.btn_cancel))
                }
                if (canSkip) {
                    TextButton(onClick = onSkip) {
                        Text(stringResource(R.string.btn_skip_conflicts))
                    }
                }
            }
        }
    )
}

@Composable
private fun collisionLine(collision: NameCollisionGroup): String {
    val names = collision.names.joinToString(", ")
    return collision.folderLabel?.let { stringResource(R.string.dialog_name_collision_in_folder, it, names) } ?: names
}
