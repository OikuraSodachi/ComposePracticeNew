package com.todokanai.composepracticenew.compose.frag

import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.dialog.FileNameDialog
import com.todokanai.composepracticenew.compose.dialog.SortDialog
import com.todokanai.composepracticenew.compose.holder.DirectoryHolder
import com.todokanai.composepracticenew.compose.presets.dropdownmenu.DropdownItem
import com.todokanai.composepracticenew.compose.presets.dropdownmenu.MyDropdownMenu
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.viewmodel.OptionDialogState

private val TopBarHeight = 48.dp

@Composable
fun OptionFrag(
    modifier: Modifier,
    dialogState: OptionDialogState,
    navigateToStorage: () -> Unit,
    dirTree: List<DirectoryItem>,
    onDirClick: (DirectoryItem) -> Unit,
    sortMode: SortMode,
    onSortModeSelected: (SortMode) -> Unit,
    newFolderTarget: String?,
    onNewFolder: (targetFolder: String, name: String) -> Unit,
    suggestFolderName: () -> String,
    validateFolderName: (targetFolder: String, name: String) -> Set<FileNameError>,
    onSettingsClick: () -> Unit,
    onExit: () -> Unit,
    selectionBar: (@Composable () -> Unit)?,
    onSearchClick: (() -> Unit)? = null,
) {
    val onNewFolderClick = remember(newFolderTarget, dialogState) {
        newFolderTarget?.let { target -> { dialogState.openNewFolder(target) } }
    }

    OptionDialogHost(
        dialogState = dialogState,
        sortMode = sortMode,
        onSortModeSelected = onSortModeSelected,
        onNewFolder = onNewFolder,
        suggestFolderName = suggestFolderName,
        validateFolderName = validateFolderName,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TopBarHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selectionBar != null) {
                selectionBar()
            } else {
                OptionTopBar(
                    navigateToStorage = navigateToStorage,
                    onNewFolderClick = onNewFolderClick,
                    onSortClick = dialogState::openSort,
                    onSettingsClick = onSettingsClick,
                    onExit = onExit,
                    onSearchClick = onSearchClick,
                )
            }
        }
        PathBreadcrumb(
            dirTree = dirTree,
            onDirClick = onDirClick,
        )
    }
}

@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
@Composable
internal fun OptionTopBar(
    navigateToStorage: () -> Unit,
    onNewFolderClick: (() -> Unit)?,
    onSortClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onExit: () -> Unit,
    onSearchClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        TextButton(
            onClick = { navigateToStorage() },
            modifier = Modifier
                .weight(1f)
        ) {
            Text(stringResource(R.string.btn_storage))
        }

        if (onSearchClick != null) {
            TextButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .weight(1f)
            ) {
                Text(stringResource(R.string.btn_search))
            }
        }

        var moreButtonExpanded by remember { mutableStateOf(false) }
        TextButton(
            modifier = Modifier
                .weight(1f)
                .wrapContentSize(),
            onClick = { moreButtonExpanded = !moreButtonExpanded }
        ) {
            Text(stringResource(R.string.btn_more))

            val newFolderLabel = stringResource(R.string.btn_create_new_folder)
            val sortLabel = stringResource(R.string.btn_sort)
            val settingsLabel = stringResource(R.string.btn_settings)
            val exitLabel = stringResource(R.string.btn_exit)
            val menuItems = remember(newFolderLabel, sortLabel, settingsLabel, exitLabel, onNewFolderClick, onSortClick, onSettingsClick, onExit) {
                listOfNotNull(
                    onNewFolderClick?.let { DropdownItem(newFolderLabel, it) },
                    DropdownItem(sortLabel, onSortClick),
                    DropdownItem(settingsLabel, onSettingsClick),
                    DropdownItem(exitLabel, onExit)
                )
            }
            MyDropdownMenu(
                contents = menuItems,
                expanded = moreButtonExpanded,
                onDismissRequest = { moreButtonExpanded = false }
            )
        }
    }
}

@Composable
internal fun PathBreadcrumb(
    dirTree: List<DirectoryItem>,
    onDirClick: (DirectoryItem) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
    ) {
        itemsIndexed(dirTree, key = { _, item -> item.path }) { index, item ->
            Row(modifier = Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) PathSeparator()
                DirectoryHolder(
                    modifier = Modifier
                        .clickable { onDirClick(item) },
                    pathName = item
                )
            }
        }
    }
}

@Composable
private fun PathSeparator() {
    Icon(
        imageVector = Icons.Filled.KeyboardArrowRight,
        contentDescription = null,
        modifier = Modifier.size(16.dp)
    )
}

@Composable
private fun OptionDialogHost(
    dialogState: OptionDialogState,
    sortMode: SortMode,
    onSortModeSelected: (SortMode) -> Unit,
    onNewFolder: (targetFolder: String, name: String) -> Unit,
    suggestFolderName: () -> String,
    validateFolderName: (targetFolder: String, name: String) -> Set<FileNameError>,
) {
    dialogState.newFolderTarget?.let { target ->
        key(dialogState.openId) {
            val suggestedName = remember { suggestFolderName() }
            FileNameDialog(
                title = stringResource(R.string.dialog_new_folder_title),
                hint = stringResource(R.string.dialog_new_folder_hint),
                initialText = suggestedName,
                validate = { name -> validateFolderName(target, name) },
                onConfirm = { name -> onNewFolder(target, name) },
                onDismiss = dialogState::dismissNewFolder,
            )
        }
    }
    if (dialogState.sortDialog) {
        SortDialog(
            selected = sortMode,
            onSelect = onSortModeSelected,
            onDismiss = dialogState::dismissSort
        )
    }
}
