package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileNameError

@Composable
fun RenameDialog(
    currentName: String,
    isDirectory: Boolean,
    onConfirm: (text:String) -> Unit,
    onDismiss: () -> Unit,
    validate: (String) -> Set<FileNameError>
){
    FileNameDialog(
        title = stringResource(R.string.dialog_rename_title),
        hint = stringResource(R.string.dialog_rename_hint),
        initialText = currentName,
        selectBaseNameOnly = !isDirectory,
        validate = validate,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Preview
@Composable
private fun RenameDialogPreview(){
    RenameDialog(
        currentName = "report.pdf",
        isDirectory = false,
        onConfirm = {},
        onDismiss = {},
        validate = { emptySet() }
    )
}
