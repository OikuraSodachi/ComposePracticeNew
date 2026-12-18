package com.todokanai.composepracticenew.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.todokanai.composepracticenew.compose.dialog.CustomProgressDialog
import com.todokanai.composepracticenew.compose.presets.dialog.OpenDialogRegistry
import com.todokanai.composepracticenew.ui.model.ShownProgress

@Composable
internal fun ProgressSection(
    shownProgress: StateFlow<ShownProgress?>,
    openDialogRegistry: OpenDialogRegistry,
    onDismiss: (instanceId: Int) -> Unit,
    onCancel: (instanceId: Int) -> Unit
) {
    val shown by shownProgress.collectAsStateWithLifecycle()
    val current = shown

    if (current != null && !openDialogRegistry.hasOpenDialog) {
        CustomProgressDialog(
            progress = current.progress,
            onDismissRequest = { onDismiss(current.instanceId) },
            onCancel = { onCancel(current.instanceId) }
        )
    }
}
