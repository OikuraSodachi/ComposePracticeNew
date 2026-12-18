package com.todokanai.composepracticenew.compose.dialog

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.inputpolicy.compose.rememberSettledInput
import kotlinx.coroutines.delay

private const val SHOW_DELAY_MILLIS = 500L

private const val MIN_SHOW_MILLIS = 500L

internal fun settleKeyOf(checkId: Long?, visible: Boolean): Long? = checkId.takeIf { visible }

@Composable
fun UploadCheckingDialog(checkId: Long?, onCancel: (checkId: Long) -> Unit) {
    val checking = checkId != null
    var visible by remember { mutableStateOf(false) }
    var shownAt by remember { mutableStateOf(0L) }
    val settled = rememberSettledInput(settleKeyOf(checkId, visible))
    val cancel = { checkId?.let { id -> settled.run { onCancel(id) } } }

    LaunchedEffect(checking) {
        if (checking) {
            if (!visible) {
                delay(SHOW_DELAY_MILLIS)
                visible = true
                shownAt = SystemClock.uptimeMillis()
            }
        } else if (visible) {
            delay(MIN_SHOW_MILLIS - (SystemClock.uptimeMillis() - shownAt))
            visible = false
        }
    }

    if (!visible) return
    AppAlertDialog(
        onDismissRequest = { cancel() },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(stringResource(R.string.dialog_upload_checking_message))
            }
        },
        confirmButton = {
            TextButton(onClick = { cancel() }) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
