package com.todokanai.composepracticenew.compose.presets.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R

@Composable
fun <E> EditTextDialog(
    modifier: Modifier,
    title: String,
    defaultText:String,
    initialText: String = "",
    initialSelection: TextRange = TextRange(0, initialText.length),
    dismissText: String = stringResource(R.string.btn_cancel),
    confirmText: String = stringResource(R.string.btn_confirm),
    validate: (String) -> Set<E>,
    errorMessage: @Composable (E) -> String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extraValid: () -> Boolean = { true },
    extraContent: @Composable () -> Unit = {}
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialText, initialSelection))
    }
    var edited by rememberSaveable { mutableStateOf(initialText.isNotEmpty()) }
    val currentValidate by rememberUpdatedState(validate)
    val text by remember { derivedStateOf { field.text } }
    val errors by remember { derivedStateOf { currentValidate(text) } }
    val shownError = if (edited) errors.firstOrNull() else null
    val focusRequester = remember { FocusRequester() }

    ConfirmCancelDialog(
        modifier = modifier,
        title = title,
        onConfirm = { onConfirm(field.text) },
        onDismiss = onDismiss,
        canConfirm = { errors.isEmpty() && extraValid() },
        confirmText = confirmText,
        dismissText = dismissText
    ) {
        Column {
            TextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                value = field,
                placeholder = {Text(defaultText)},
                onValueChange = {
                    if (it.text != field.text) edited = true
                    field = it
                },
                singleLine = true,
                isError = shownError != null,
                supportingText = shownError?.let { error -> @Composable { Text(errorMessage(error)) } }
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            extraContent()
        }
    }
}

@Preview
@Composable
private fun EditTextDialogPreview(){
    EditTextDialog(
        modifier = Modifier,
        title = "title",
        defaultText = "default text",
        validate = { if (it.isBlank()) setOf("blank") else emptySet() },
        errorMessage = { it },
        onConfirm = {},
        onDismiss = {}
    )
}
