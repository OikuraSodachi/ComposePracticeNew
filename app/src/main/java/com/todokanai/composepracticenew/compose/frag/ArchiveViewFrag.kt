package com.todokanai.composepracticenew.compose.frag

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.BottomButtonAction
import com.todokanai.composepracticenew.compose.BottomButtons
import com.todokanai.composepracticenew.compose.ConfirmButtons
import com.todokanai.composepracticenew.compose.dialog.ArchivePasswordDialog
import com.todokanai.composepracticenew.compose.dialog.DeleteDialog
import com.todokanai.composepracticenew.compose.dialog.InfoDialog
import com.todokanai.composepracticenew.compose.holder.ArchiveEntryHolder
import com.todokanai.composepracticenew.compose.listview.FolderRows
import com.todokanai.composepracticenew.compose.listview.ListWithBottomButtons
import com.todokanai.composepracticenew.compose.listview.RenameActions
import com.todokanai.composepracticenew.compose.listview.SelectAllBar
import com.todokanai.composepracticenew.compose.listview.SelectionRenameDialogs
import com.todokanai.composepracticenew.compose.listview.dragSelectGesture
import com.todokanai.composepracticenew.compose.listview.rememberFolderScrollState
import com.todokanai.composepracticenew.compose.listview.rememberTypeIcons
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.ui.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.ArchiveSelectMode
import com.todokanai.composepracticenew.ui.model.DragSelection
import com.todokanai.composepracticenew.ui.model.ARCHIVE_FOLDER_SEPARATOR
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.ui.model.clickActionOf
import com.todokanai.composepracticenew.viewmodel.ArchiveEditActions
import com.todokanai.composepracticenew.viewmodel.ArchivePasswordStateHolder
import com.todokanai.composepracticenew.viewmodel.ArchiveViewContent
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogState
import com.todokanai.composepracticenew.viewmodel.ArchiveViewSelection
import com.todokanai.composepracticenew.viewmodel.ArchiveViewUiState
import com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel

internal fun archiveListKeyOf(row: ArchiveEntryRow): Any = when (val key = row.key) {
    is ArchiveEntryKey.Item -> key.index
    is ArchiveEntryKey.Folder -> key.name
    is ArchiveEntryKey.UnsafePath -> key.index
}

internal fun archiveFolderRowsOf(rows: List<ArchiveEntryRow>): FolderRows<ArrayList<String>, ArchiveEntryRow> =
    FolderRows(rows, ::archiveListKeyOf, folderListKeyOf = { it.last() }, identityOf = { it.name })

@Composable
private fun rememberArchiveScrollState(uiState: ArchiveViewUiState): LazyListState {
    val loaded = uiState.content as? ArchiveViewContent.Loaded
    return rememberFolderScrollState(
        shownFolder = loaded?.let { ArrayList(uiState.folderNames) },
        rows = archiveFolderRowsOf(loaded?.rows.orEmpty()),
        parentOf = { names -> if (names.isEmpty()) null else ArrayList(names.dropLast(1)) }
    )
}

@Composable
fun ArchiveViewFrag(
    modifier: Modifier,
    viewModel: ArchiveViewViewModel,
    onCopy: () -> Unit,
    onAddFiles: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingRename by viewModel.edit.pendingRename.collectAsStateWithLifecycle()
    val infoSummary by viewModel.info.summary.collectAsStateWithLifecycle()
    val dialogState = rememberArchiveViewDialogState()
    val listState = rememberArchiveScrollState(uiState)
    val renameActions = remember(viewModel) {
        RenameActions(
            onSubmitItem = viewModel.edit::submitRename,
            onRename = viewModel.edit::rename,
            validate = viewModel.edit::validateRename,
            onConfirmOverwrite = viewModel.edit::confirmRename,
            onCancelOverwrite = viewModel.edit::cancelRename,
        )
    }
    val selectedRows: () -> List<ArchiveEntryRow> = { selectedRowsOf(uiState.selection) }
    val rows = (uiState.content as? ArchiveViewContent.Loaded)?.rows.orEmpty()
    val isMultiSelect = uiState.selection is ArchiveViewSelection.MultiSelect

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ArchiveHeader(
                modifier = if (isMultiSelect) Modifier.clearAndSetSemantics {} else Modifier,
                archiveName = uiState.archiveName,
                folderNames = uiState.folderNames
            )
            if (isMultiSelect) {
                SelectAllBar(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.background),
                    items = rows,
                    keyOf = ::archiveListKeyOf,
                    selectedList = selectedRows,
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
                when (val selection = uiState.selection) {
                    is ArchiveViewSelection.MultiSelect -> ArchiveSelectionButtons(
                        modifier = Modifier,
                        actions = selection.actions,
                        onCopy = onCopy,
                        onShowInfo = viewModel.info::show,
                        onRename = dialogState.entryActions::openRename,
                        onDelete = dialogState.entryActions::openDelete,
                        onMove = viewModel.edit::startMove
                    )
                    ArchiveViewSelection.Moving ->
                        ConfirmButtons(modifier = Modifier, confirm = viewModel.edit::confirmMove, cancel = viewModel.edit::cancelMove, confirmLabelRes = R.string.btn_move_here)
                    ArchiveViewSelection.None -> ArchiveMenuBar(modifier = Modifier, canAdd = uiState.canAdd, onAddFiles = onAddFiles)
                }
            }
        ) { contentPadding ->
            ArchiveContent(
                modifier = Modifier.fillMaxSize(),
                content = uiState.content,
                listState = listState,
                contentPadding = contentPadding,
                selectMode = uiState.selection.mode,
                selectedKeys = selectedKeysOf(uiState.selection),
                onRetry = viewModel::retry,
                onRowClick = viewModel::onRowClick,
                startSelection = { anchor -> startDragSelection(uiState.selection, anchor, viewModel::startMultiSelect) },
                onReplaceSelection = viewModel::replaceSelection
            )
        }
    }
    ArchiveEntryDialogs(
        dialogState = dialogState,
        selectedList = selectedRowsOf(uiState.selection),
        infoSummary = infoSummary,
        onDismissInfo = viewModel.info::dismiss,
        rename = renameActions,
        pendingRename = pendingRename,
        onDelete = { viewModel.edit.submitDelete()?.let(viewModel.edit::delete) },
    )
}

@Composable
private fun ArchiveEntryDialogs(
    dialogState: ArchiveViewDialogState,
    selectedList: List<ArchiveEntryRow>,
    infoSummary: SelectionSummary?,
    onDismissInfo: () -> Unit,
    rename: RenameActions<ArchiveEntryRow, ArchiveEntryTarget>,
    pendingRename: PendingRename?,
    onDelete: () -> Unit,
) {
    infoSummary?.let { InfoDialog(summary = it, onDismiss = onDismissInfo) }
    SelectionRenameDialogs(
        openId = dialogState.openId,
        selectedList = selectedList,
        isOpen = dialogState.entryActions.renameDialog,
        onDismiss = dialogState.entryActions::dismissRename,
        nameOf = { it.name },
        isDirectoryOf = { it.kind == ArchiveEntryRowKind.FOLDER },
        rename = rename,
        pendingRename = pendingRename,
    )
    if (dialogState.entryActions.deleteDialog) {
        DeleteDialog(
            onConfirm = onDelete,
            onDismiss = dialogState.entryActions::dismissDelete
        )
    }
}

@Composable
fun ArchivePasswordHost(passwordState: ArchivePasswordStateHolder) {
    val passwordRequest by passwordState.request.collectAsStateWithLifecycle()
    passwordRequest?.let { request ->
        key(request.id) {
            ArchivePasswordDialog(
                archiveName = request.archiveName,
                prompt = request.prompt,
                onConfirm = { password -> passwordState.answer(request.id, password) },
                onCancel = { passwordState.cancel(request.id) }
            )
        }
    }
}

@Composable
private fun ArchiveHeader(modifier: Modifier, archiveName: String, folderNames: List<String>) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = archiveName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)
        )
        Text(
            text = folderNames.joinToString(separator = ARCHIVE_FOLDER_SEPARATOR, prefix = ARCHIVE_FOLDER_SEPARATOR),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ArchiveMenuBar(modifier: Modifier, canAdd: Boolean, onAddFiles: () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        TextButton(onClick = onAddFiles, enabled = canAdd, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.btn_add_to_archive))
        }
    }
}

@Composable
private fun ArchiveSelectionButtons(
    modifier: Modifier,
    actions: ArchiveEditActions,
    onCopy: () -> Unit,
    onShowInfo: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
) {
    val primaryActions = remember(onCopy) { listOf(BottomButtonAction(R.string.btn_copy, onCopy)) }
    val moreActions = remember(actions, onShowInfo, onRename, onDelete, onMove) {
        buildList {
            add(BottomButtonAction(R.string.btn_info, onShowInfo))
            if (actions.canRename) add(BottomButtonAction(R.string.btn_rename, onRename))
            if (actions.canMove) add(BottomButtonAction(R.string.btn_move, onMove))
            if (actions.canDelete) add(BottomButtonAction(R.string.btn_delete, onDelete))
        }
    }
    BottomButtons(modifier = modifier, primaryActions = primaryActions, moreActions = moreActions)
}

@Composable
private fun ArchiveContent(
    modifier: Modifier,
    content: ArchiveViewContent,
    listState: LazyListState,
    contentPadding: PaddingValues,
    selectMode: ArchiveSelectMode,
    selectedKeys: Set<ArchiveEntryKey>,
    onRetry: () -> Unit,
    onRowClick: (ArchiveEntryRow) -> Unit,
    startSelection: (ArchiveEntryRow) -> DragSelection<ArchiveEntryRow>?,
    onReplaceSelection: (List<ArchiveEntryRow>) -> Unit
) {
    when (content) {
        ArchiveViewContent.Loading -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ArchiveViewContent.Failed -> Column(
            modifier = modifier
                .wrapContentSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stringResource(R.string.archive_view_failed), textAlign = TextAlign.Center)
            content.detail?.let {
                Text(text = it.asString(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
            Button(onClick = onRetry) {
                Text(text = stringResource(R.string.btn_retry))
            }
        }
        is ArchiveViewContent.Loaded ->
            if (content.rows.isEmpty()) {
                Text(text = stringResource(R.string.archive_view_empty), modifier = modifier.wrapContentSize())
            } else {
                ArchiveEntryList(
                    modifier = modifier,
                    rows = content.rows,
                    listState = listState,
                    contentPadding = contentPadding,
                    selectMode = selectMode,
                    selectedKeys = selectedKeys,
                    onRowClick = onRowClick,
                    startSelection = startSelection,
                    onReplaceSelection = onReplaceSelection
                )
            }
    }
}

@Composable
private fun ArchiveEntryList(
    modifier: Modifier,
    rows: List<ArchiveEntryRow>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    selectMode: ArchiveSelectMode,
    selectedKeys: Set<ArchiveEntryKey>,
    onRowClick: (ArchiveEntryRow) -> Unit,
    startSelection: (ArchiveEntryRow) -> DragSelection<ArchiveEntryRow>?,
    onReplaceSelection: (List<ArchiveEntryRow>) -> Unit
) {
    val typeIcons = rememberTypeIcons()
    LazyColumn(
        modifier = modifier.dragSelectGesture(
            listState = listState,
            items = rows,
            keyOf = ::archiveListKeyOf,
            startSelection = startSelection,
            onReplaceSelection = onReplaceSelection
        ),
        state = listState,
        contentPadding = contentPadding
    ) {
        items(rows, key = ::archiveListKeyOf) { row ->
            ArchiveEntryHolder(
                modifier = Modifier,
                row = row,
                isSelected = row.key in selectedKeys,
                clickEnabled = selectMode.clickActionOf(row) != ItemClickAction.IGNORE,
                typeIcons = typeIcons,
                onClick = { onRowClick(row) }
            )
        }
    }
}

private fun selectedRowsOf(selection: ArchiveViewSelection): List<ArchiveEntryRow> = when (selection) {
    ArchiveViewSelection.None, ArchiveViewSelection.Moving -> emptyList()
    is ArchiveViewSelection.MultiSelect -> selection.selected
}

private fun selectedKeysOf(selection: ArchiveViewSelection): Set<ArchiveEntryKey> = when (selection) {
    ArchiveViewSelection.None, ArchiveViewSelection.Moving -> emptySet()
    is ArchiveViewSelection.MultiSelect -> selection.keys
}

private fun startDragSelection(
    selection: ArchiveViewSelection,
    anchor: ArchiveEntryRow,
    onStartMultiSelect: (ArchiveEntryRow) -> Unit
): DragSelection<ArchiveEntryRow>? = when (selection) {
    ArchiveViewSelection.Moving -> null
    ArchiveViewSelection.None -> DragSelection.fresh(::archiveListKeyOf).also { onStartMultiSelect(anchor) }
    is ArchiveViewSelection.MultiSelect -> DragSelection.startingAt(anchor, selection.selected, ::archiveListKeyOf)
}
