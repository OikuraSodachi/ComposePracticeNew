package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.compose.holder.FileHolder
import com.todokanai.composepracticenew.compose.util.verticalScrollbar
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.DragSelection
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.viewmodel.ChildCountSource

private val ScrollbarTouchTargetWidth = 48.dp

internal fun fileListKeyOf(item: FileHolderItem): Any = item.path

@Composable
fun rememberListingScrollState(listing: ListingUiState, parentOf: (String) -> String?): LazyListState {
    val loaded = listing as? ListingUiState.Loaded
    val rows = FolderRows<String, FileHolderItem>(loaded?.items.orEmpty(), ::fileListKeyOf, folderListKeyOf = { it }, identityOf = { it.path })
    return rememberFolderScrollState(loaded?.key?.path, rows, parentOf)
}

@Composable
fun FileListView(
    modifier: Modifier,
    listState: LazyListState,
    contentPadding: PaddingValues,
    fileHolderItemList: List<FileHolderItem>,
    childCounts: ChildCountSource?,
    selectedList: () -> List<FileHolderItem>,
    selectMode: SelectMode,
    clickActionOf: (FileHolderItem) -> ItemClickAction,
    onOpen: (FileHolderItem) -> Unit,
    tryStartMultiSelect: (FileHolderItem) -> Boolean,
    onReplaceSelection: (List<FileHolderItem>) -> Unit,
    addToList: (FileHolderItem) -> Unit,
    removeFromList: (FileHolderItem) -> Unit
) {
    val typeIcons = rememberTypeIcons()

    val selectedPathsState = remember(selectedList) {
        derivedStateOf { selectedList().mapTo(HashSet()) { it.path } }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .dragSelectGesture(
                listState = listState,
                items = fileHolderItemList,
                keyOf = ::fileListKeyOf,
                startSelection = { anchor -> startDragSelection(selectMode, anchor, selectedList, tryStartMultiSelect) },
                onReplaceSelection = onReplaceSelection
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = contentPadding
        ) {
            items(fileHolderItemList, key = ::fileListKeyOf) { fileHolderItem ->

                val isSelected by remember(fileHolderItem.path, selectedPathsState) {
                    derivedStateOf { fileHolderItem.path in selectedPathsState.value }
                }

                FileHolder(
                    modifier = Modifier,
                    file = fileHolderItem,
                    isSelected = isSelected,
                    typeIcons = typeIcons,
                    childCount = childCounts?.takeIf { fileHolderItem.isDirectory }?.let { childCountOf(it, fileHolderItem) },
                    onClick = {
                        when (clickActionOf(fileHolderItem)) {
                            ItemClickAction.TOGGLE -> if (isSelected) removeFromList(fileHolderItem) else addToList(fileHolderItem)
                            ItemClickAction.OPEN -> onOpen(fileHolderItem)
                            ItemClickAction.IGNORE -> {}
                        }
                    }
                )
            }
        }
        Spacer(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding())
                .fillMaxHeight()
                .width(ScrollbarTouchTargetWidth)
                .verticalScrollbar(listState)
        )
    }
}

private fun startDragSelection(
    selectMode: SelectMode,
    anchor: FileHolderItem,
    selectedList: () -> List<FileHolderItem>,
    tryStartMultiSelect: (FileHolderItem) -> Boolean
): DragSelection<FileHolderItem>? = when (selectMode) {
    SelectMode.Default -> if (tryStartMultiSelect(anchor)) DragSelection.fresh(::fileListKeyOf) else null
    SelectMode.MultiSelect -> DragSelection.startingAt(anchor, selectedList(), ::fileListKeyOf)
    is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy, is SelectMode.Upload -> null
}

@Composable
private fun childCountOf(childCounts: ChildCountSource, directory: FileHolderItem): ChildCountInfo =
    key(childCounts, directory) {
        val count = remember { childCounts.countOf(directory) }
        count.collectAsStateWithLifecycle(initialValue = childCounts.currentOf(directory)).value
    }
