package com.todokanai.composepracticenew.compose.frag

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.listview.DirectoryListingContent
import com.todokanai.composepracticenew.compose.listview.FileListView
import com.todokanai.composepracticenew.compose.listview.ListWithBottomButtons
import com.todokanai.composepracticenew.compose.listview.SelectAllBar
import com.todokanai.composepracticenew.compose.listview.fileListKeyOf
import com.todokanai.composepracticenew.compose.listview.rememberListingScrollState
import com.todokanai.composepracticenew.compose.listview.selectAllTargetsOf
import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.allowsPathBarNavigation
import com.todokanai.composepracticenew.ui.model.pickerMode
import com.todokanai.composepracticenew.viewmodel.ArchiveAddPickerViewModel

@Composable
fun ArchiveAddPickerFrag(
    modifier: Modifier,
    viewModel: ArchiveAddPickerViewModel,
    canAdd: Boolean,
    onConfirm: () -> Unit,
) {
    val listing by viewModel.listing.collectAsStateWithLifecycle()
    val selection = viewModel.selectionState.collectAsStateWithLifecycle()
    val dirTree by viewModel.dirTreeStateHolder.dirTree.collectAsStateWithLifecycle()
    val selectMode by remember(selection) { derivedStateOf { selection.value.pickerMode() } }
    val selectedList: () -> List<FileHolderItem> = { selection.value.selected }
    val listState = rememberListingScrollState(listing)

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            PickerHeader(
                modifier = if (selectMode == SelectMode.MultiSelect) Modifier.clearAndSetSemantics {} else Modifier,
                archiveName = viewModel.archiveName,
                dirTree = dirTree,
                onDirClick = { entry -> if (selectMode.allowsPathBarNavigation) viewModel.dirTreeStateHolder.onDirClick(entry) }
            )
            if (selectMode == SelectMode.MultiSelect) {
                SelectAllBar(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.background),
                    items = selectAllTargetsOf(listing),
                    keyOf = ::fileListKeyOf,
                    selectedList = selectedList,
                    onReplaceSelection = viewModel::replaceSelection
                )
            }
        }
        HorizontalDivider()
        ListWithBottomButtons(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            buttons = {
                PickerButtons(
                    modifier = Modifier,
                    selectedCount = selection.value.selected.size,
                    canAdd = canAdd,
                    onCancel = viewModel::close,
                    onConfirm = onConfirm
                )
            }
        ) { buttonsPadding ->
            DirectoryListingContent(
                modifier = Modifier.fillMaxSize(),
                listing = listing,
                onRetry = viewModel::retryListing
            ) { loaded ->
                FileListView(
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                    contentPadding = buttonsPadding,
                    fileHolderItemList = loaded.items,
                    childCounts = null,
                    selectedList = selectedList,
                    selectMode = selectMode,
                    clickActionOf = { pickerClickActionOf(selectMode == SelectMode.MultiSelect, it) },
                    onOpen = viewModel::openFolder,
                    onStartMultiSelect = viewModel::startMultiSelect,
                    onReplaceSelection = viewModel::replaceSelection,
                    addToList = viewModel::select,
                    removeFromList = viewModel::deselect
                )
            }
        }
    }
}

internal fun pickerClickActionOf(isMultiSelect: Boolean, item: FileHolderItem): ItemClickAction = when {
    isMultiSelect -> ItemClickAction.TOGGLE
    item.isDirectory -> ItemClickAction.OPEN
    else -> ItemClickAction.TOGGLE
}

@Composable
private fun PickerHeader(
    modifier: Modifier,
    archiveName: String,
    dirTree: List<DirectoryItem>,
    onDirClick: (DirectoryItem) -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.archive_add_picker_title, archiveName),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)
        )
        PathBreadcrumb(dirTree = dirTree, onDirClick = onDirClick)
    }
}

@Composable
private fun PickerButtons(
    modifier: Modifier,
    selectedCount: Int,
    canAdd: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.btn_cancel))
        }
        TextButton(onClick = onConfirm, enabled = canAdd && selectedCount > 0, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.btn_add_picked, selectedCount))
        }
    }
}
