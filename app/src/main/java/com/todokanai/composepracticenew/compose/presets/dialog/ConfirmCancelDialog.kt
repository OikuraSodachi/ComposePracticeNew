package com.todokanai.composepracticenew.compose.presets.dialog

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R

@Composable
fun ConfirmCancelDialog(
    modifier: Modifier,
    title: String?,
    onConfirm: (() -> Unit)?,
    onDismiss: () -> Unit,
    canConfirm: () -> Boolean = { true },
    confirmText: String = stringResource(R.string.btn_confirm),
    dismissText: String = stringResource(R.string.btn_cancel),
    contentScrollsItself: Boolean = false,
    content: @Composable () -> Unit
) {
    AppAlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = title?.let { t -> @Composable { Text(text = t) } },
        text = content,
        textScrollsItself = contentScrollsItself,
        confirmButton = {
            onConfirm?.let {
                GuardedConfirmButton(
                    text = confirmText,
                    canConfirm = canConfirm,
                    onConfirm = {
                        it()
                        onDismiss()
                    }
                )
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text(text = dismissText)
            }
        }
    )
}

@Preview
@Composable
private fun ConfirmCancelDialogPreview() {
    ConfirmCancelDialog(
        modifier = Modifier,
        title = "title",
        onConfirm = {},
        onDismiss = {}
    ) {
        Text("content")
    }
}
