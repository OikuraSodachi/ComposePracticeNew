package com.todokanai.composepracticenew.compose.presets.dialog

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R

@Composable
fun <T> SingleChoiceDialog(
    title: String?,
    options: List<T>,
    selected: T,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmCancelDialog(
        modifier = Modifier,
        title = title,
        onConfirm = null,
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.btn_dismiss),
        contentScrollsItself = true
    ) {
        LazyColumn(modifier = Modifier.selectableGroup()) {
            items(options) { option ->
                OptionRow(
                    label = labelOf(option),
                    isSelected = option == selected,
                    onSelect = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
private fun OptionRow(
    label: String,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            modifier = Modifier
                .minimumInteractiveComponentSize()
        )
        Spacer(
            modifier = Modifier
                .padding(10.dp)
        )
        Text(text = label)
    }
}
