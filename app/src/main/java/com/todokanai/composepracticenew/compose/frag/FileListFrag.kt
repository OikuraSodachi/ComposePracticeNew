package com.todokanai.composepracticenew.compose.frag

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.compose.StorageSwitchBar
import com.todokanai.composepracticenew.compose.listview.BottomButtonListView
import com.todokanai.composepracticenew.compose.listview.DirectoryListingContent
import com.todokanai.composepracticenew.compose.listview.FileListView
import com.todokanai.composepracticenew.compose.listview.fileListKeyOf
import com.todokanai.composepracticenew.compose.listview.ListWithBottomButtons
import com.todokanai.composepracticenew.compose.listview.LocalTransferActions
import com.todokanai.composepracticenew.compose.listview.RenameActions
import com.todokanai.composepracticenew.compose.listview.SelectAllBar
import com.todokanai.composepracticenew.compose.listview.SelectionInfoActions
import com.todokanai.composepracticenew.compose.listview.CompressActions
import com.todokanai.composepracticenew.compose.listview.rememberBottomButtonDialogState
import com.todokanai.composepracticenew.compose.listview.rememberListingDialogState
import com.todokanai.composepracticenew.compose.listview.rememberListingScrollState
import com.todokanai.composepracticenew.compose.listview.selectAllTargetsOf
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.allowsPathBarNavigation
import com.todokanai.composepracticenew.ui.model.clickActionOf
import com.todokanai.composepracticenew.ui.model.ListingKey
import com.todokanai.composepracticenew.viewmodel.ChildCountSource
import com.todokanai.composepracticenew.viewmodel.FileListViewModel
import com.todokanai.composepracticenew.viewmodel.FileSearchViewModel
import com.todokanai.composepracticenew.viewmodel.LocalSelectionActions
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

@Composable
fun FileListFrag(
    modifier: Modifier,
    selectMode: LocalSelectMode,
    selectedList: () -> List<FileHolderItem>,
    selectionActions: () -> LocalSelectionActions,
    info: SelectionInfoActions,
    transfer: LocalTransferActions,
    onStartMultiSelect: (FileHolderItem) -> Unit,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
    onResetSelection: () -> Unit,
    onSubmitSelection: () -> SubmittedSelection?,
    onSubmitItem: () -> SubmittedItem?,
    addToList: (FileHolderItem) -> Unit,
    removeFromList: (FileHolderItem) -> Unit,
    onReplaceSelection: (List<FileHolderItem>) -> Unit,
    childCountsFor: (ListingKey) -> ChildCountSource,
    remoteSwitchVisible: Boolean,
    onSwitchToRemote: () -> Unit,
    navigateToStorage: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    viewModel: FileListViewModel,
    searchViewModel: FileSearchViewModel
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle()
    val pendingRename by viewModel.entryNaming.pendingRename.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortModeStateHolder.sortMode.collectAsStateWithLifecycle()
    val dirTree by viewModel.dirTreeStateHolder.dirTree.collectAsStateWithLifecycle()
    val newFolderTarget by viewModel.entryNaming.newFolderTarget.collectAsStateWithLifecycle()
    val searchState = searchViewModel.state.collectAsStateWithLifecycle()
    val isSearchOpen by remember(searchState) { derivedStateOf { searchState.value != null } }
    val listState = rememberListingScrollState(uiState.value.listing, viewModel.dirTreeStateHolder::parentOf)
    val compressActions = remember(viewModel) {
        CompressActions(
            onCompress = viewModel::compress,
            suggestBaseName = viewModel.archiveNaming::suggestName,
            validateName = viewModel.archiveNaming::validateName,
        )
    }
    val renameActions = remember(viewModel, onSubmitItem) {
        RenameActions(
            onSubmitItem = onSubmitItem,
            onRename = viewModel::rename,
            validate = viewModel.entryNaming::validateRename,
            onConfirmOverwrite = viewModel.entryNaming::confirmRename,
            onCancelOverwrite = viewModel.entryNaming::cancelRename,
        )
    }

    BackHandler(enabled = selectMode == SelectMode.MultiSelect, onBack = onResetSelection)

    if (isSearchOpen) {
        FileSearchFrag(modifier = modifier, selectMode = selectMode, viewModel = searchViewModel, navigating = viewModel.navigating)
        return
    }

    val optionDialogState = rememberOptionDialogState()
    val buttonDialogState = rememberBottomButtonDialogState()
    val listingDialogState = rememberListingDialogState()

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        OptionFrag(
            modifier = Modifier,
            dialogState = optionDialogState,
            navigateToStorage = navigateToStorage,
            dirTree = dirTree,
            onDirClick = { entry -> if (selectMode.allowsPathBarNavigation) viewModel.dirTreeStateHolder.onDirClick(entry) },
            sortMode = sortMode,
            onSortModeSelected = viewModel.sortModeStateHolder::onSortModeSelected,
            newFolderTarget = newFolderTarget,
            onNewFolder = viewModel::newFolder,
            suggestFolderName = viewModel.entryNaming::suggestNewFolderName,
            validateFolderName = viewModel.entryNaming::validateNewFolderName,
            onSettingsClick = onOpenSettings,
            onExit = onExit,
            selectionBar = if (selectMode == SelectMode.MultiSelect) {
                {
                    SelectAllBar(
                        modifier = Modifier.fillMaxHeight(),
                        items = selectAllTargetsOf(uiState.value.listing),
                        keyOf = ::fileListKeyOf,
                        selectedList = selectedList,
                        onReplaceSelection = onReplaceSelection
                    )
                }
            } else null,
            onSearchClick = searchViewModel::open.takeIf { selectMode != SelectMode.MultiSelect }
        )
        ListWithBottomButtons(
            modifier = Modifier.weight(1f),
            buttons = {
                BottomButtonListView(
                    modifier = Modifier,
                    dialogState = buttonDialogState,
                    selectMode = selectMode,
                    onSelectOperation = onSelectOperation,
                    onResetSelection = onResetSelection,
                    onSubmitSelection = onSubmitSelection,
                    selectedList = selectedList,
                    info = info,
                    transfer = transfer,
                    onRequestConfirm = viewModel::requestConfirm,
                    compress = compressActions,
                    selectionActions = selectionActions(),
                    rename = renameActions,
                    pendingRename = pendingRename,
                    onDelete = viewModel::delete
                )
            }
        ) { buttonsPadding ->
            DirectoryListingContent(
                modifier = Modifier.fillMaxSize(),
                listing = uiState.value.listing,
                onRetry = viewModel::retryListing,
                dialogState = listingDialogState
            ) { loaded ->
                FileListView(
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                    contentPadding = buttonsPadding,
                    fileHolderItemList = loaded.items,
                    childCounts = childCountsFor(loaded.key),
                    selectedList = selectedList,
                    selectMode = selectMode,
                    clickActionOf = { selectMode.clickActionOf(it) },
                    onOpen = viewModel::openItem,
                    tryStartMultiSelect = { first -> viewModel.tryStartSelection { onStartMultiSelect(first) } },
                    onReplaceSelection = onReplaceSelection,
                    addToList = addToList,
                    removeFromList = removeFromList
                )
            }
        }

        StorageSwitchBar(
            isRemote = false,
            remoteVisible = remoteSwitchVisible,
            onSwitchToLocal = {},
            onSwitchToRemote = onSwitchToRemote
        )
    }

}
