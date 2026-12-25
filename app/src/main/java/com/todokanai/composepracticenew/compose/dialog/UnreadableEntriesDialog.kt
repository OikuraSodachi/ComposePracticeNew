package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.ui.model.failureReasonTextOf

@Composable
fun UnreadableEntriesDialog(reasons: List<FailureReason>, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_unreadable_entries_title, reasons.size)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(reasons) { reason -> Text(failureReasonTextOf(reason).asString()) }
            }
        },
        textScrollsItself = true,
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_confirm))
            }
        }
    )
}
