package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.SingleChoiceDialog
import com.todokanai.composepracticenew.model.SortMode

@Composable
fun SortDialog(
    selected: SortMode,
    onSelect: (SortMode) -> Unit,
    onDismiss: () -> Unit
){
    SingleChoiceDialog(
        title = null,
        options = SortMode.entries,
        selected = selected,
        labelOf = { sortModeLabel(it) },
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}

@Composable
private fun sortModeLabel(mode: SortMode): String = when (mode) {
    SortMode.BY_DEFAULT -> stringResource(R.string.sort_by_default)
    SortMode.BY_NAME_ASCENDING -> stringResource(R.string.sort_by_name_ascending)
    SortMode.BY_NAME_DESCENDING -> stringResource(R.string.sort_by_name_descending)
    SortMode.BY_SIZE_ASCENDING -> stringResource(R.string.sort_by_size_ascending)
    SortMode.BY_SIZE_DESCENDING -> stringResource(R.string.sort_by_size_descending)
    SortMode.BY_TYPE_ASCENDING -> stringResource(R.string.sort_by_type_ascending)
    SortMode.BY_TYPE_DESCENDING -> stringResource(R.string.sort_by_type_descending)
    SortMode.BY_DATE_ASCENDING -> stringResource(R.string.sort_by_date_ascending)
    SortMode.BY_DATE_DESCENDING -> stringResource(R.string.sort_by_date_descending)
}

@Preview
@Composable
private fun SortDialogPreview(){
    SortDialog(
        selected = SortMode.BY_NAME_ASCENDING,
        onSelect = {},
        onDismiss = {}
    )
}
