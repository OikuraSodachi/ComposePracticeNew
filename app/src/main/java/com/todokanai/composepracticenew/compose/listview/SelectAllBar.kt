package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState

@Composable
fun <T> SelectAllBar(
    modifier: Modifier,
    items: List<T>,
    keyOf: (T) -> Any,
    selectedList: () -> List<T>,
    onReplaceSelection: (List<T>) -> Unit
) {
    // items·keyOf·selectedList를 키로 — 목록이나 선택 출처가 바뀌면 다시 만든다. derivedStateOf는 selectedList()가 읽는 선택 목록 State를 추적해 체크박스 상태가 바뀔 때만 리컴포지션한다
    val toggleState by remember(items, keyOf, selectedList) {
        derivedStateOf { selectAllStateOf(items, selectedList(), keyOf) }
    }
    // selectedList를 키로 — 선택 목록 State를 추적해 선택한 수가 바뀔 때만 리컴포지션한다
    val selectedCount by remember(selectedList) { derivedStateOf { selectedList().size } }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .triStateToggleable(
                state = toggleState,
                role = Role.Checkbox,
                onClick = { onReplaceSelection(selectionAfterSelectAllToggle(items, selectedList(), keyOf)) }
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TriStateCheckbox(state = toggleState, onClick = null)
        Text(text = stringResource(R.string.select_all))
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.selected_count, selectedCount),
            modifier = Modifier.padding(end = 12.dp)
        )
    }
}

internal fun selectAllTargetsOf(listing: ListingUiState): List<FileHolderItem> =
    (listing as? ListingUiState.Loaded)?.items.orEmpty()

internal fun <T> selectAllStateOf(items: List<T>, selected: List<T>, keyOf: (T) -> Any): ToggleableState {
    val selectedKeys = selected.mapTo(HashSet(), keyOf)
    val selectedInList = items.count { keyOf(it) in selectedKeys }
    return when {
        selectedInList == 0 -> ToggleableState.Off
        selectedInList == items.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

internal fun <T> selectionAfterSelectAllToggle(items: List<T>, selected: List<T>, keyOf: (T) -> Any): List<T> =
    if (selectAllStateOf(items, selected, keyOf) == ToggleableState.On) emptyList() else items
