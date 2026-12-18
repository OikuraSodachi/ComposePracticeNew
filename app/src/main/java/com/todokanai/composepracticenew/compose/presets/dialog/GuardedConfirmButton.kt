package com.todokanai.composepracticenew.compose.presets.dialog

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.todokanai.inputpolicy.compose.rememberOnceInput

@Composable
fun GuardedConfirmButton(
    text: String,
    canConfirm: () -> Boolean,
    onConfirm: () -> Unit,
) {
    val once = rememberOnceInput()
    Button(
        onClick = { if (canConfirm()) once.run(onConfirm) },
        enabled = canConfirm()
    ) {
        Text(text = text)
    }
}
