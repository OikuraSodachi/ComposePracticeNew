package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.ConfirmCancelDialog

@Composable
fun DeleteDialog(
    onConfirm: ()->Unit,
    onDismiss:()->Unit
){
    ConfirmCancelDialog(
        modifier = Modifier,
        title = null,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    ) {
        Text(text = stringResource(R.string.dialog_delete_message))
    }
}

@Preview
@Composable
private fun DeleteDialogPreview(){
    Surface() {
        DeleteDialog(
            onConfirm = {  },
            onDismiss = { }
        )
    }
}
