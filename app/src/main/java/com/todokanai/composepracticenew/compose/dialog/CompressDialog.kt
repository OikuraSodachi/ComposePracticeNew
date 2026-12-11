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
    // 키 없음(호스트가 연 회차로 key) — 회전에도 유지한다: 회전 뒤 꺼진 줄 모르고 확인하면 비밀번호 없는 압축 파일이 만들어지므로
    var protect by rememberSaveable { mutableStateOf(false) }
    // 키 없음 — 비밀번호를 저장 상태(Bundle)에 남기지 않도록 remember만 쓴다. 회전하면 비워지며, 빈 비밀번호로는 확인할 수 없어 다시 입력하게 된다
    var password by remember { mutableStateOf("") }
    // 위와 같은 이유로 remember만 쓴다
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

/**
 * 확인 입력란은 입력이 있고 비밀번호와 다를 때만 불일치를 표시한다 — 입력하기 전부터 오류가 보이지 않도록.
 */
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
