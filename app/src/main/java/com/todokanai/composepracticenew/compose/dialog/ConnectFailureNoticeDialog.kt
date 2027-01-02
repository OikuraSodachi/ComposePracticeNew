package com.todokanai.composepracticenew.compose.dialog

import androidx.annotation.StringRes
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.asString

@Composable
fun ConnectFailureNoticeDialog(kind: ConnectFailureDialog, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes(kind))) },
        text = { Text(messageTextOf(kind).asString()) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_confirm))
            }
        }
    )
}

@StringRes
private fun titleRes(kind: ConnectFailureDialog): Int = when (kind) {
    ConnectFailureDialog.UnreadableServer -> R.string.dialog_unreadable_server_title
    is ConnectFailureDialog.BinaryTypeRefused -> R.string.dialog_binary_type_refused_title
    ConnectFailureDialog.InvalidPort -> R.string.dialog_invalid_port_title
    ConnectFailureDialog.CredentialsUnencodable -> R.string.dialog_unencodable_credentials_title
}

private fun messageTextOf(kind: ConnectFailureDialog): UiText = when (kind) {
    ConnectFailureDialog.UnreadableServer -> UiText.Resource(R.string.dialog_unreadable_server_message)
    is ConnectFailureDialog.BinaryTypeRefused -> UiText.Resource(R.string.dialog_binary_type_refused_message, listOf(kind.reply))
    ConnectFailureDialog.InvalidPort -> UiText.Resource(
        R.string.dialog_invalid_port_message,
        listOf(RemoteStorageItem.PORT_RANGE.first, RemoteStorageItem.PORT_RANGE.last)
    )
    ConnectFailureDialog.CredentialsUnencodable -> UiText.Resource(R.string.dialog_unencodable_credentials_message)
}
