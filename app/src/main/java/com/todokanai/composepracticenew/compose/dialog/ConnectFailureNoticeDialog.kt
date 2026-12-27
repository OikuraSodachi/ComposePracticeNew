package com.todokanai.composepracticenew.compose.dialog

import androidx.annotation.StringRes
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog

@Composable
fun ConnectFailureNoticeDialog(kind: ConnectFailureDialog, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes(kind))) },
        text = { Text(stringResource(messageRes(kind))) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_confirm))
            }
        }
    )
}

@StringRes
private fun titleRes(kind: ConnectFailureDialog): Int = when (kind) {
    ConnectFailureDialog.UNREADABLE_SERVER -> R.string.dialog_unreadable_server_title
    ConnectFailureDialog.BINARY_TYPE_REFUSED -> R.string.dialog_binary_type_refused_title
    ConnectFailureDialog.INVALID_PORT -> R.string.dialog_invalid_port_title
    ConnectFailureDialog.CREDENTIALS_UNENCODABLE -> R.string.dialog_unencodable_credentials_title
}

@StringRes
private fun messageRes(kind: ConnectFailureDialog): Int = when (kind) {
    ConnectFailureDialog.UNREADABLE_SERVER -> R.string.dialog_unreadable_server_message
    ConnectFailureDialog.BINARY_TYPE_REFUSED -> R.string.dialog_binary_type_refused_message
    ConnectFailureDialog.INVALID_PORT -> R.string.dialog_invalid_port_message
    ConnectFailureDialog.CREDENTIALS_UNENCODABLE -> R.string.dialog_unencodable_credentials_message
}
