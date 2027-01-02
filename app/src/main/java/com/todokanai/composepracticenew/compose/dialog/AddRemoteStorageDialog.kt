package com.todokanai.composepracticenew.compose.dialog

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.ConfirmCancelDialog
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.myobjects.AppConstants
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.ui.model.RemoteStorageInput
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRemoteStorageDialog(
    onConfirm: (RemoteStorageInput) -> Unit,
    onDismiss: () -> Unit,
    violations: (RemoteStorageInput) -> Set<RemoteStorageInputError>,
    initialValue: RemoteStorageItem? = null
) {
    val encodingOptions = AppConstants.REMOTE_ENCODING_OPTIONS
    var name by rememberSaveable { mutableStateOf(initialValue?.name ?: "") }
    var address by rememberSaveable { mutableStateOf(initialValue?.address ?: "") }
    var port by rememberSaveable { mutableStateOf((initialValue?.port ?: RemoteProtocolSettings.Ftp.DEFAULT_PORT).toString()) }
    var id by rememberSaveable { mutableStateOf(initialValue?.userId ?: "") }
    var password by rememberSaveable { mutableStateOf(initialValue?.password ?: "") }
    var selectedEncoding by rememberSaveable { mutableStateOf(initialEncodingOf(initialValue?.settings)) }
    var encodingExpanded by remember { mutableStateOf(false) }
    var nameEdited by rememberSaveable { mutableStateOf(false) }
    var addressEdited by rememberSaveable { mutableStateOf(false) }
    var portEdited by rememberSaveable { mutableStateOf(false) }

    fun currentInput() = RemoteStorageInput(
        editedId = initialValue?.id,
        name = name,
        address = address,
        port = port,
        userId = id,
        password = password,
        settings = RemoteProtocolSettings.Ftp(selectedEncoding)
    )

    val currentViolations by rememberUpdatedState(violations)

    val errors by remember { derivedStateOf { currentViolations(currentInput()) } }
    val nameError = nameEdited && RemoteStorageInputError.NAME_BLANK in errors
    val addressError = addressEdited && RemoteStorageInputError.ADDRESS_BLANK in errors
    val portError = portEdited && RemoteStorageInputError.PORT_OUT_OF_RANGE in errors

    ConfirmCancelDialog(
        modifier = Modifier,
        title = stringResource(titleResOf(initialValue)),
        onConfirm = { onConfirm(currentInput()) },
        onDismiss = onDismiss,
        canConfirm = { errors.isEmpty() }
    ) {
        Column {
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = name,
                placeholder = { Text(stringResource(R.string.dialog_add_remote_storage_name_hint)) },
                onValueChange = {
                    name = it
                    nameEdited = true
                },
                singleLine = true,
                isError = nameError,
                supportingText = errorSupportingText(nameError, R.string.error_remote_storage_name_required)
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = address,
                placeholder = { Text(stringResource(R.string.dialog_add_remote_storage_address_hint)) },
                onValueChange = {
                    address = it
                    addressEdited = true
                },
                singleLine = true,
                isError = addressError,
                supportingText = errorSupportingText(addressError, R.string.error_remote_storage_address_required)
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = port,
                placeholder = { Text(stringResource(R.string.dialog_add_remote_storage_port_hint)) },
                onValueChange = {
                    port = it
                    portEdited = true
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = portError,
                supportingText = errorSupportingText(
                    portError,
                    R.string.error_remote_storage_port_range,
                    RemoteStorageItem.PORT_RANGE.first,
                    RemoteStorageItem.PORT_RANGE.last
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = id,
                placeholder = { Text(stringResource(R.string.dialog_add_remote_storage_id_hint)) },
                onValueChange = { id = it },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = password,
                placeholder = { Text(stringResource(R.string.dialog_add_remote_storage_pw_hint)) },
                onValueChange = { password = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(modifier = Modifier.height(8.dp))
            ExposedDropdownMenuBox(
                expanded = encodingExpanded,
                onExpandedChange = { encodingExpanded = it }
            ) {
                TextField(
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    value = selectedEncoding,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.dialog_add_remote_storage_encoding_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = encodingExpanded) },
                    colors = ExposedDropdownMenuDefaults.textFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = encodingExpanded,
                    onDismissRequest = { encodingExpanded = false }
                ) {
                    encodingOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                selectedEncoding = option
                                encodingExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun initialEncodingOf(settings: RemoteProtocolSettings?): String = when (settings) {
    is RemoteProtocolSettings.Ftp -> settings.encoding
    null -> RemoteProtocolSettings.Ftp.DEFAULT_ENCODING
}

@StringRes
private fun titleResOf(initialValue: RemoteStorageItem?): Int =
    if (initialValue != null) R.string.dialog_edit_remote_storage_title else R.string.dialog_add_remote_storage_title

private fun errorSupportingText(
    isError: Boolean,
    @StringRes messageRes: Int,
    vararg messageArgs: Any
): (@Composable () -> Unit)? =
    if (isError) ({ Text(stringResource(messageRes, *messageArgs)) }) else null

@Preview
@Composable
private fun AddRemoteStorageDialogPreview() {
    AddRemoteStorageDialog(
        onConfirm = {},
        onDismiss = {},
        violations = { setOf(RemoteStorageInputError.NAME_BLANK, RemoteStorageInputError.ADDRESS_BLANK) }
    )
}
