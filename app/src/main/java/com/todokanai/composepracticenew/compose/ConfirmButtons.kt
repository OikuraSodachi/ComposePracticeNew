package com.todokanai.composepracticenew.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.SelectMode

@Composable
fun ConfirmButtons(
    modifier: Modifier,
    confirm:()->Unit,
    cancel:()->Unit,
    @StringRes confirmLabelRes: Int
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        TextButton(
            onClick = cancel,
            Modifier.weight(1f)
        ) {
            Text(stringResource(R.string.btn_cancel))
        }
        TextButton(
            onClick = confirm,
            Modifier.weight(1f)
        ) {
            Text(stringResource(confirmLabelRes))
        }
    }
}

@Preview
@Composable
private fun ConfirmButtonsPreview(){
    Surface() {
        ConfirmButtons(
            modifier = Modifier,
            confirm = {},
            cancel = {},
            confirmLabelRes = SelectMode.LocalOperation.Unzip.labelRes
        )
    }
}
