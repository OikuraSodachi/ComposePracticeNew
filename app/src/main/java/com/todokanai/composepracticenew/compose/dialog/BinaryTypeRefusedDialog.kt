package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog

/** 연결은 이미 종료됐으므로 확인 버튼만 둔다. */
@Composable
fun BinaryTypeRefusedDialog(onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_binary_type_refused_title)) },
        text = { Text(stringResource(R.string.dialog_binary_type_refused_message)) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_confirm))
            }
        }
    )
}
