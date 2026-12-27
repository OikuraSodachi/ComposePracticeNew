package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog

@Composable
fun UnencodableCredentialsDialog(onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_unencodable_credentials_title)) },
        text = { Text(stringResource(R.string.dialog_unencodable_credentials_message)) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_confirm))
            }
        }
    )
}
