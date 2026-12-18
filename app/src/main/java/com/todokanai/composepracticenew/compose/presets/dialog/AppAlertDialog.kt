package com.todokanai.composepracticenew.compose.presets.dialog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

@Stable
class OpenDialogRegistry {

    private var openCount by mutableStateOf(0)

    val hasOpenDialog: Boolean get() = openCount > 0

    internal fun open() {
        openCount++
    }

    internal fun close() {
        openCount--
    }
}

val LocalOpenDialogRegistry = staticCompositionLocalOf<OpenDialogRegistry?> { null }

@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    textScrollsItself: Boolean = false
) {
    RegisterOpenDialog()
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        title = title,
        text = if (text == null || textScrollsItself) text else { { ScrollableText(text) } }
    )
}

@Composable
private fun ScrollableText(content: @Composable () -> Unit) {
    val scrollState = rememberScrollState()
    Box(modifier = Modifier.verticalScroll(scrollState)) {
        content()
    }
}

@Composable
private fun RegisterOpenDialog() {
    val registry = LocalOpenDialogRegistry.current ?: return
    DisposableEffect(registry) {
        registry.open()
        onDispose { registry.close() }
    }
}
