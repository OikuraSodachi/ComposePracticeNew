package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.checkbox.LabeledCheckbox
import com.todokanai.composepracticenew.model.FileNameError

@Composable
fun CompressDialog(
    initialBaseName: String,
    onConfirm: (baseName: String, password: String?) -> Unit,
    onDismiss: () -> Unit,
    validate: (String) -> Set<FileNameError>
){
    var protect by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }

    FileNameDialog(
        title = stringResource(R.string.dialog_zip_title),
        hint = stringResource(R.string.dialog_zip_hint),
        initialText = initialBaseName,
        validate = validate,
        onConfirm = { baseName -> onConfirm(baseName, password.takeIf { protect }) },
        onDismiss = onDismiss,
        extraValid = { !protect || isPasswordReady(password, confirmation) }
    ) {
        PasswordSettingFields(
            protect = protect,
            onProtectChange = { protect = it },
            password = password,
            onPasswordChange = { password = it },
            confirmation = confirmation,
            onConfirmationChange = { confirmation = it }
        )
    }
}

@Composable
private fun PasswordSettingFields(
    protect: Boolean,
    onProtectChange: (Boolean) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    confirmation: String,
    onConfirmationChange: (String) -> Unit,
) {
    Column {
        LabeledCheckbox(
            checked = protect,
            onCheckedChange = onProtectChange,
            label = stringResource(R.string.dialog_zip_password_protect)
        )
        if (protect) {
            PasswordField(
                value = password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.dialog_password_label)
            )
            PasswordField(
                value = confirmation,
                onValueChange = onConfirmationChange,
                label = stringResource(R.string.dialog_password_confirm_label),
                error = if (confirmation.isNotEmpty() && confirmation != password) stringResource(R.string.dialog_password_mismatch) else null
            )
        }
    }
}

private fun isPasswordReady(password: String, confirmation: String): Boolean =
    password.isNotEmpty() && password == confirmation

@Preview
@Composable
private fun CompressDialogPreview(){
    CompressDialog(
        initialBaseName = "Download",
        onConfirm = { _, _ -> },
        onDismiss = {},
        validate = { emptySet() }
    )
}
