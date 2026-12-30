package com.todokanai.composepracticenew.compose.frag

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.compose.StorageSwitchBar
import com.todokanai.composepracticenew.compose.listview.DirectoryListingContent
import com.todokanai.composepracticenew.compose.listview.FileListView
import com.todokanai.composepracticenew.compose.listview.fileListKeyOf
import com.todokanai.composepracticenew.compose.listview.ListWithBottomButtons
import com.todokanai.composepracticenew.compose.listview.RemoteBottomButtonListView
import com.todokanai.composepracticenew.compose.listview.RenameActions
import com.todokanai.composepracticenew.compose.listview.SelectAllBar
import com.todokanai.composepracticenew.compose.listview.rememberListingDialogState
import com.todokanai.composepracticenew.compose.listview.rememberListingScrollState
import com.todokanai.composepracticenew.compose.listview.rememberRemoteBottomButtonDialogState
import com.todokanai.composepracticenew.compose.listview.selectAllTargetsOf
import com.todokanai.composepracticenew.ui.model.RemoteSelectMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.allowsPathBarNavigation
import com.todokanai.composepracticenew.ui.model.clickActionOf
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.viewmodel.RemoteFileListViewModel
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection
import kotlinx.coroutines.flow.StateFlow

@Composable
private fun RemoteFileListConnectionEffects(
    noSession: StateFlow<Boolean>,
    onNoSession: () -> Unit,
) {
    val isWithoutSession by noSession.collectAsStateWithLifecycle()

    LaunchedEffect(isWithoutSession) {
        if (isWithoutSession) onNoSession()
    }
}

@Composable
fun RemoteFileListFrag(
    modifier: Modifier,
    selectMode: RemoteSelectMode,
    selectedList: () -> List<FileHolderItem>,
    onStartMultiSelect: (FileHolderItem) -> Unit,
    onResetSelection: () -> Unit,
    onSubmitSelection: () -> SubmittedSelection?,
    onSubmitItem: () -> SubmittedItem?,
    addToList: (FileHolderItem) -> Unit,
    removeFromList: (FileHolderItem) -> Unit,
    onReplaceSelection: (List<FileHolderItem>) -> Unit,
    onSwitchToLocal: () -> Unit,
    onEnterDownloadMode: () -> Unit,
    onConfirmUpload: () -> Unit,
    onNoSession: () -> Unit,
    navigateToStorage: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    viewModel: RemoteFileListViewModel
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortModeStateHolder.sortMode.collectAsStateWithLifecycle()
    val dirTree by viewModel.dirTreeStateHolder.dirTree.collectAsStateWithLifecycle()
    val newFolderTarget by viewModel.entryNaming.newFolderTarget.collectAsStateWithLifecycle()
    val pendingRename by viewModel.entryNaming.pendingRename.collectAsStateWithLifecycle()
    val optionDialogState = rememberOptionDialogState()
    val buttonDialogState = rememberRemoteBottomButtonDialogState()
    val listingDialogState = rememberListingDialogState()
    val listState = rememberListingScrollState(uiState.value.listing, viewModel.dirTreeStateHolder::parentOf)
    val renameActions = remember(viewModel, onSubmitItem) {
        RenameActions(
            onSubmitItem = onSubmitItem,
            onRename = viewModel::onRename,
            validate = viewModel.entryNaming::validateRename,
            onConfirmOverwrite = viewModel.entryNaming::confirmRename,
            onCancelOverwrite = viewModel.entryNaming::cancelRename,
        )
    }

    RemoteFileListConnectionEffects(
        noSession = viewModel.noSession,
        onNoSession = onNoSession,
    )

    BackHandler(enabled = selectMode == SelectMode.MultiSelect, onBack = onResetSelection)

    Column(modifier = modifier.fillMaxSize()) {
        OptionFrag(
            modifier = Modifier,
            dialogState = optionDialogState,
            navigateToStorage = navigateToStorage,
            dirTree = dirTree,
            onDirClick = { entry -> if (selectMode.allowsPathBarNavigation) viewModel.dirTreeStateHolder.onDirClick(entry) },
            sortMode = sortMode,
            onSortModeSelected = viewModel.sortModeStateHolder::onSortModeSelected,
            newFolderTarget = newFolderTarget,
            onNewFolder = viewModel::onMakeDirectory,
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
            } else null
        )
        ListWithBottomButtons(
            modifier = Modifier.weight(1f),
            buttons = {
                RemoteBottomButtonListView(
                    modifier = Modifier,
                    dialogState = buttonDialogState,
                    selectMode = selectMode,
                    onResetSelection = onResetSelection,
                    onSubmitSelection = onSubmitSelection,
                    selectedList = selectedList,
                    rename = renameActions,
                    pendingRename = pendingRename,
                    onDelete = viewModel::onDelete,
                    onEnterDownloadMode = onEnterDownloadMode,
                    onConfirmUpload = onConfirmUpload,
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
                    childCounts = null,
                    selectedList = selectedList,
                    selectMode = selectMode,
                    clickActionOf = { selectMode.clickActionOf(it) },
                    onOpen = viewModel::openFolder,
                    tryStartMultiSelect = { first -> onStartMultiSelect(first); true },
                    onReplaceSelection = onReplaceSelection,
                    addToList = addToList,
                    removeFromList = removeFromList
                )
            }
        }

        StorageSwitchBar(
            isRemote = true,
            remoteVisible = true,
            onSwitchToLocal = onSwitchToLocal,
            onSwitchToRemote = {}
        )
    }
}
