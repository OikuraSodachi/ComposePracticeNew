package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.EditTextDialog
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FileNameParts

@Composable
fun FileNameDialog(
    title: String,
    hint: String,
    initialText: String = "",
    selectBaseNameOnly: Boolean = false,
    validate: (String) -> Set<FileNameError>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extraValid: () -> Boolean = { true },
    extraContent: @Composable () -> Unit = {}
) {
    EditTextDialog(
        modifier = Modifier,
        title = title,
        defaultText = hint,
        initialText = initialText,
        initialSelection = initialSelection(initialText, selectBaseNameOnly),
        validate = validate,
        errorMessage = { fileNameErrorMessage(it) },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        extraValid = extraValid,
        extraContent = extraContent
    )
}

private fun initialSelection(initialText: String, selectBaseNameOnly: Boolean): TextRange =
    TextRange(0, if (selectBaseNameOnly) FileNameParts.baseNameEnd(initialText) else initialText.length)

@Composable
private fun fileNameErrorMessage(error: FileNameError): String = when (error) {
    FileNameError.BLANK -> stringResource(R.string.error_file_name_blank)
    FileNameError.LEADING_OR_TRAILING_WHITESPACE -> stringResource(R.string.error_file_name_edge_whitespace)
    FileNameError.CONTAINS_PATH_SEPARATOR -> stringResource(R.string.error_file_name_path_separator)
    FileNameError.CONTAINS_CONTROL_CHAR -> stringResource(R.string.error_file_name_control_char)
    FileNameError.RESERVED_NAME -> stringResource(R.string.error_file_name_reserved)
    FileNameError.TOO_LONG -> stringResource(R.string.error_file_name_too_long)
    FileNameError.NOT_ENCODABLE -> stringResource(R.string.error_file_name_not_encodable)
    FileNameError.EXISTS_AS_OTHER_TYPE -> stringResource(R.string.error_file_name_other_type)
    FileNameError.UNVERIFIABLE_LOCATION -> stringResource(R.string.error_file_name_unverifiable_location)
}

@Preview
@Composable
private fun FileNameDialogPreview() {
    FileNameDialog(
        title = "title",
        hint = "name",
        validate = { emptySet() },
        onConfirm = {},
        onDismiss = {}
    )
}
