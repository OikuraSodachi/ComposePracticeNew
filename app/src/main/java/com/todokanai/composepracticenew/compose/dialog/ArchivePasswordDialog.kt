package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.compose.presets.dialog.GuardedConfirmButton
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt

@Composable
fun ArchivePasswordDialog(
    archiveName: String,
    prompt: ArchivePasswordPrompt,
    onConfirm: (password: String) -> Unit,
    onCancel: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    AppAlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.dialog_archive_password_title)) },
        text = {
            Column {
                Text(stringResource(R.string.dialog_archive_password_message, archiveName))
                Spacer(Modifier.height(8.dp))
                PasswordField(
                    modifier = Modifier.focusRequester(focusRequester),
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.dialog_password_label),
                    error = retryReasonRes(prompt)?.let { stringResource(it) }
                )
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
            }
        },
        confirmButton = {
            GuardedConfirmButton(
                text = stringResource(R.string.btn_confirm),
                canConfirm = { password.isNotEmpty() },
                onConfirm = { onConfirm(password) }
            )
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}

private fun retryReasonRes(prompt: ArchivePasswordPrompt): Int? = when (prompt) {
    ArchivePasswordPrompt.FIRST -> null
    ArchivePasswordPrompt.WRONG -> R.string.dialog_archive_password_wrong
    ArchivePasswordPrompt.WRONG_OR_DAMAGED -> R.string.dialog_archive_password_wrong_or_damaged
}

@Preview
@Composable
private fun ArchivePasswordDialogPreview() {
    ArchivePasswordDialog(
        archiveName = "photos.zip",
        prompt = ArchivePasswordPrompt.WRONG,
        onConfirm = {},
        onCancel = {}
    )
}
