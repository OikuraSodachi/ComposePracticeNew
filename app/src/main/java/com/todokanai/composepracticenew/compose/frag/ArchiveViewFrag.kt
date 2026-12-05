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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.todokanai.composepracticenew.compose.listview.ListWithBottomButtons
import com.todokanai.composepracticenew.compose.listview.RenameActions
import com.todokanai.composepracticenew.compose.listview.SelectAllBar
import com.todokanai.composepracticenew.compose.listview.SelectionRenameDialogs
import com.todokanai.composepracticenew.compose.listview.dragSelectGesture
import com.todokanai.composepracticenew.compose.listview.rememberTypeIcons
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.DragSelection
import com.todokanai.composepracticenew.ui.model.ARCHIVE_FOLDER_SEPARATOR
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.viewmodel.ArchiveViewContent
import com.todokanai.composepracticenew.viewmodel.ArchiveViewSelection
import com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel

/**
 * 내용 보기 목록 행의 LazyColumn 키. 드래그 선택(dragSelectGesture)이 손가락 아래 행을 이 키로 찾으므로 목록과 제스처가 함께 쓴다.
 * 한 폴더의 행만 구분하면 된다([ArchiveEntryKey]) — 파일은 압축 파일 안의 순번(Int), 폴더는 이름(String, 같은 이름의 폴더는 합쳐 있다)으로, 타입이 달라 서로 겹치지 않으며 Bundle에 담긴다.
 * @param row 행
 * @return 지금 폴더 안에서 행마다 하나인 키
 */
internal fun archiveListKeyOf(row: ArchiveEntryRow): Any = when (val key = row.key) {
    is ArchiveEntryKey.Item -> key.index
    is ArchiveEntryKey.Folder -> key.name
}

/**
 * 압축 파일 내용 보기 화면. 위에 압축 파일 이름과 지금 폴더를, 아래에 지금 폴더의 항목을 보인다.
 * 목록 아래에는 메뉴 줄(압축 파일에 파일 추가)을 늘 겹쳐 그린다 — 넣을 수 없는 압축 파일이거나 목록을 다 읽지 않았으면 항목을 비활성으로 보인다.
 * 길게 눌러 끌면 다중 선택으로 들어가며, 다중 선택 중에는 위쪽 이름 자리에 모두 선택 바를, 메뉴 줄 자리에 같은 높이의 작업 버튼(복사, 더보기의 이름 변경)을 겹쳐 그린다.
 * 이름 변경은 하나만 골랐고 고칠 수 있는 압축 파일일 때만 보이며, 압축 해제 위치 밖을 가리키는 경로 항목에는 보이지 않는다.
 * 이동은 고른 항목을 꺼내 이동 모드로 들어가고, 이동 모드에서는 메뉴 줄 자리에 취소·여기로 이동 버튼을 겹쳐 그린다.
 * 비밀번호 질문은 이 화면이 아니라 [ArchivePasswordHost]가 띄운다 — 고르는 화면이 이 화면 대신 보이는 동안에도 묻도록.
 * @param modifier 화면의 배치를 정하는 Modifier
 * @param viewModel 목록 읽기·폴더 탐색·선택을 맡는 ViewModel
 * @param onCopy 복사 버튼이 부르는 콜백 — 고른 항목을 꺼내 로컬 목록에서 목적지를 고르게 한다
 * @param onAddFiles 메뉴 줄의 압축 파일에 파일 추가가 부르는 콜백 — 넣을 로컬 항목을 고르는 화면을 연다
 */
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
    // 지금 폴더(이름 목록)를 키로 — 다른 폴더로 가면 맨 위부터 새로 시작한다(파일 목록의 rememberListingScrollState와 같은 규칙).
    // rememberSaveable이라 화면 회전 뒤에도 같은 폴더의 위치가 복원된다
    val listState = rememberSaveable(uiState.folderNames, saver = LazyListState.Saver) { LazyListState() }
    /** 부를 때의 선택 목록을 읽는 함수. uiState State를 읽어, 모두 선택 바의 derivedStateOf가 선택 변경을 추적한다. */
    val selectedRows: () -> List<ArchiveEntryRow> = { selectedRowsOf(uiState.selection) }
    /** 지금 폴더의 행들 — 모두 선택의 대상. 다 읽지 않았으면 빈 목록. */
    val rows = (uiState.content as? ArchiveViewContent.Loaded)?.rows.orEmpty()
    /** 다중 선택 중인지 여부. */
    val isMultiSelect = uiState.selection is ArchiveViewSelection.MultiSelect

    Column(modifier = modifier.fillMaxSize()) {
        // 다중 선택 중에는 이름 자리 위에 모두 선택 바를 같은 크기로 겹친다 — 목록 위에 새 줄을 더하면 목록이 밀려 진행 중인 드래그 선택이 어긋난다(#520)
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
        // 메뉴 줄·복사 버튼은 목록 위에 같은 높이로 겹쳐 그리고 그 높이를 목록 안쪽 여백으로만 받는다 — 다중 선택으로 들어갈 때 목록 크기가 바뀌면 진행 중인 드래그 선택이 어긋난다(#520)
        ListWithBottomButtons(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            buttons = {
                if (isMultiSelect) {
                    ArchiveSelectionButtons(
                        modifier = Modifier,
                        canRename = canRename(selectedRowsOf(uiState.selection), uiState.canEdit),
                        canDelete = canDelete(selectedRowsOf(uiState.selection), uiState.canEdit),
                        canMove = canMove(selectedRowsOf(uiState.selection), uiState.canEdit),
                        onCopy = onCopy,
                        onShowInfo = viewModel.info::show,
                        onRename = dialogState.entryActions::openRename,
                        onDelete = dialogState.entryActions::openDelete,
                        onMove = viewModel::startMove
                    )
                } else if (uiState.selection == ArchiveViewSelection.Moving) {
                    ConfirmButtons(modifier = Modifier, confirm = viewModel::confirmMove, cancel = viewModel::cancelMove, confirmLabelRes = R.string.btn_move_here)
                } else {
                    ArchiveMenuBar(modifier = Modifier, canAdd = uiState.canAdd, onAddFiles = onAddFiles)
                }
            }
        ) { contentPadding ->
            ArchiveContent(
                modifier = Modifier.fillMaxSize(),
                content = uiState.content,
                listState = listState,
                contentPadding = contentPadding,
                isMultiSelect = isMultiSelect,
                selectedKeys = selectedKeysOf(uiState.selection),
                onRetry = viewModel::retry,
                onRowClick = viewModel::onRowClick,
                startSelection = { anchor -> startDragSelection(uiState.selection, anchor, viewModel::startMultiSelect) },
                onReplaceSelection = viewModel::replaceSelection
            )
        }
    }
    ArchiveEntryDialogs(viewModel = viewModel, dialogState = dialogState, selectedList = selectedRowsOf(uiState.selection), pendingRename = pendingRename, infoSummary = infoSummary)
}

/**
 * 고른 항목의 정보 다이얼로그, 이름 변경 다이얼로그와 그 덮어쓰기 확인, 삭제 확인을 띄운다. 로컬·원격 목록과 같은 부품([InfoDialog], [SelectionRenameDialogs], [DeleteDialog])을 쓴다.
 * @param viewModel 정보 다이얼로그를 닫고 이름 변경·삭제 대상을 꺼내 실행하는 내용 보기 ViewModel
 * @param dialogState 이 화면의 다이얼로그 열림 상태
 * @param selectedList 지금 고른 행들
 * @param pendingRename 덮어쓰기 확인을 기다리는 이름 변경. null이면 확인 다이얼로그를 표시하지 않음
 * @param infoSummary 정보 다이얼로그에 표시할 요약. null이면 정보 다이얼로그를 표시하지 않음
 */
@Composable
private fun ArchiveEntryDialogs(
    viewModel: ArchiveViewViewModel,
    dialogState: ArchiveViewDialogState,
    selectedList: List<ArchiveEntryRow>,
    pendingRename: PendingRename?,
    infoSummary: SelectionSummary?,
) {
    infoSummary?.let { InfoDialog(summary = it, onDismiss = viewModel.info::dismiss) }
    // viewModel을 키로 — 콜백이 모두 이 ViewModel이 가진 [edit]의 함수라, 같은 화면이면 묶음을 다시 만들 필요가 없다
    val rename = remember(viewModel) {
        RenameActions(
            onSubmitItem = viewModel.edit::submitRename,
            onRename = viewModel.edit::rename,
            validate = viewModel.edit::validateRename,
            onConfirmOverwrite = viewModel.edit::confirmRename,
            onCancelOverwrite = viewModel.edit::cancelRename,
        )
    }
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
            onConfirm = { viewModel.edit.submitDelete()?.let(viewModel.edit::delete) },
            onDismiss = dialogState.entryActions::dismissDelete
        )
    }
}

/**
 * 고른 행들의 이름을 바꿀 수 있는지 판정한다. 압축 해제 위치 밖을 가리키는 경로 항목은 위치가 정해지지 않아 이름을 바꾸지 않는다.
 * @param selected 고른 행들
 * @param canEdit 고칠 수 있는 압축 파일이고 목록을 다 읽었는지
 * @return 하나만 골랐고 이름을 바꿀 수 있는 항목이면 true
 */
private fun canRename(selected: List<ArchiveEntryRow>, canEdit: Boolean): Boolean =
    canEdit && selected.singleOrNull()?.let { it.kind != ArchiveEntryRowKind.UNSAFE_PATH } == true

/**
 * 고른 행들을 지울 수 있는지 판정한다. 압축 해제 위치 밖을 가리키는 경로 항목도 지울 수 있다.
 * @param selected 고른 행들
 * @param canEdit 고칠 수 있는 압축 파일이고 목록을 다 읽었는지
 * @return 하나 이상 골랐으면 true
 */
private fun canDelete(selected: List<ArchiveEntryRow>, canEdit: Boolean): Boolean = canEdit && selected.isNotEmpty()

/**
 * 고른 행들을 옮길 수 있는지 판정한다. 압축 해제 위치 밖을 가리키는 경로 항목은 위치가 정해지지 않아 옮기지 않는다.
 * @param selected 고른 행들
 * @param canEdit 고칠 수 있는 압축 파일이고 목록을 다 읽었는지
 * @return 하나 이상 골랐고 모두 옮길 수 있는 항목이면 true
 */
private fun canMove(selected: List<ArchiveEntryRow>, canEdit: Boolean): Boolean =
    canEdit && selected.isNotEmpty() && selected.none { it.kind == ArchiveEntryRowKind.UNSAFE_PATH }

/**
 * 목록 읽기가 묻는 비밀번호 질문을 띄운다. 내용 보기와 고르는 화면 중 어느 쪽이 보이든 묻도록 두 화면 밖에 둔다.
 * @param viewModel 비밀번호 질문을 보관하는 내용 보기 ViewModel
 */
@Composable
fun ArchivePasswordHost(viewModel: ArchiveViewViewModel) {
    val passwordRequest by viewModel.password.request.collectAsStateWithLifecycle()
    passwordRequest?.let { request ->
        // 질문 id를 키로 — 다시 물을 때 앞서 입력한 비밀번호가 새 질문에 남지 않도록 다이얼로그 상태를 새로 만든다
        key(request.id) {
            ArchivePasswordDialog(
                archiveName = request.archiveName,
                prompt = request.prompt,
                onConfirm = { password -> viewModel.password.answer(request.id, password) },
                onCancel = { viewModel.password.cancel(request.id) }
            )
        }
    }
}

/**
 * 압축 파일 이름과 지금 폴더.
 * @param modifier 배치를 정하는 Modifier
 * @param archiveName 압축 파일 이름
 * @param folderNames 루트부터 들어간 폴더 이름들
 */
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

/**
 * 다중 선택이 아닐 때 목록 아래에 겹쳐 그리는 메뉴 줄. 높이는 [ArchiveSelectionButtons]([BottomButtons])와 같다 — 다중 선택으로 들어가도 목록 둘레가 움직이지 않도록.
 * @param modifier 배치를 정하는 Modifier
 * @param canAdd 지금 이 압축 파일에 항목을 넣을 수 있으면 true. false면 항목을 비활성으로 보인다
 * @param onAddFiles 압축 파일에 파일 추가가 부르는 콜백
 */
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

/**
 * 다중 선택 중 목록 아래에 겹쳐 그리는 작업 버튼. 로컬 목록과 같은 하단 버튼([BottomButtons])으로 그리며, 높이는 [ArchiveMenuBar]와 같다.
 * @param modifier 배치를 정하는 Modifier
 * @param canRename 더보기에 이름 변경을 넣는지
 * @param canDelete 더보기에 삭제를 넣는지
 * @param canMove 더보기에 이동을 넣는지
 * @param onCopy 복사 버튼이 부르는 콜백
 * @param onShowInfo 고른 항목의 정보 다이얼로그를 여는 콜백
 * @param onRename 이름 변경 다이얼로그를 여는 콜백
 * @param onDelete 삭제 확인 다이얼로그를 여는 콜백
 * @param onMove 고른 항목을 꺼내 이동 모드로 들어가는 콜백
 */
@Composable
private fun ArchiveSelectionButtons(
    modifier: Modifier,
    canRename: Boolean,
    canDelete: Boolean,
    canMove: Boolean,
    onCopy: () -> Unit,
    onShowInfo: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
) {
    // 콜백과 canRename·canDelete·canMove를 키로 — 선택이 바뀌어 이름 변경·삭제·이동을 넣을지가 달라질 때만 항목 목록을 다시 만든다
    val primaryActions = remember(onCopy) { listOf(BottomButtonAction(R.string.btn_copy, onCopy)) }
    val moreActions = remember(canRename, canDelete, canMove, onShowInfo, onRename, onDelete, onMove) {
        buildList {
            add(BottomButtonAction(R.string.btn_info, onShowInfo))
            if (canRename) add(BottomButtonAction(R.string.btn_rename, onRename))
            if (canMove) add(BottomButtonAction(R.string.btn_move, onMove))
            if (canDelete) add(BottomButtonAction(R.string.btn_delete, onDelete))
        }
    }
    BottomButtons(modifier = modifier, primaryActions = primaryActions, moreActions = moreActions)
}

/**
 * 목록 영역. 읽는 중 표시, 읽기 실패 안내와 다시 시도 버튼, 빈 폴더 안내, 또는 항목 목록을 보인다.
 * @param modifier 목록 영역의 크기·배치를 정하는 Modifier
 * @param content 목록 영역의 상태
 * @param listState 항목 목록의 스크롤 상태
 * @param contentPadding 항목 목록의 안쪽 여백. 겹쳐 그린 버튼 높이를 받아 마지막 행이 버튼에 가리지 않게 한다
 * @param isMultiSelect 다중 선택 중이면 true
 * @param selectedKeys 선택된 행의 키
 * @param onRetry 다시 시도 버튼이 부르는 콜백
 * @param onRowClick 행을 눌렀을 때 부르는 콜백
 * @param startSelection 길게 누른 행으로 드래그 선택을 시작하는 함수
 * @param onReplaceSelection 드래그 범위를 반영한 선택 목록을 전달하는 콜백
 */
@Composable
private fun ArchiveContent(
    modifier: Modifier,
    content: ArchiveViewContent,
    listState: LazyListState,
    contentPadding: PaddingValues,
    isMultiSelect: Boolean,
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
                    isMultiSelect = isMultiSelect,
                    selectedKeys = selectedKeys,
                    onRowClick = onRowClick,
                    startSelection = startSelection,
                    onReplaceSelection = onReplaceSelection
                )
            }
    }
}

/**
 * 지금 폴더의 항목 목록. 길게 누르기는 행이 아니라 목록(dragSelectGesture)만 받는다.
 * @param modifier 목록의 크기·배치를 정하는 Modifier
 * @param rows 표시할 행들(정렬됨)
 * @param listState 목록의 스크롤 상태. 폴더마다 새로 만든 것을 받는다
 * @param contentPadding 목록의 안쪽 여백
 * @param isMultiSelect 다중 선택 중이면 true — 모든 행을 누를 수 있다
 * @param selectedKeys 선택된 행의 키
 * @param onRowClick 행을 눌렀을 때 부르는 콜백
 * @param startSelection 길게 누른 행으로 드래그 선택을 시작하는 함수
 * @param onReplaceSelection 드래그 범위를 반영한 선택 목록을 전달하는 콜백
 */
@Composable
private fun ArchiveEntryList(
    modifier: Modifier,
    rows: List<ArchiveEntryRow>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    isMultiSelect: Boolean,
    selectedKeys: Set<ArchiveEntryKey>,
    onRowClick: (ArchiveEntryRow) -> Unit,
    startSelection: (ArchiveEntryRow) -> DragSelection<ArchiveEntryRow>?,
    onReplaceSelection: (List<ArchiveEntryRow>) -> Unit
) {
    // items{} 밖에서 한 번 만들어 모든 행이 같은 인스턴스를 공유 — 행이 Strong Skipping의 인스턴스 비교로 생략된다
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
                clickEnabled = isMultiSelect || row.kind == ArchiveEntryRowKind.FOLDER,
                typeIcons = typeIcons,
                onClick = { onRowClick(row) }
            )
        }
    }
}

/**
 * 선택 상태에서 선택된 행들을 꺼낸다.
 * @param selection 선택 상태
 * @return 다중 선택이면 선택된 행들, 아니면 빈 목록
 */
private fun selectedRowsOf(selection: ArchiveViewSelection): List<ArchiveEntryRow> = when (selection) {
    ArchiveViewSelection.None, ArchiveViewSelection.Moving -> emptyList()
    is ArchiveViewSelection.MultiSelect -> selection.selected
}

/**
 * 선택 상태에서 선택된 행의 키를 꺼낸다.
 * @param selection 선택 상태
 * @return 다중 선택이면 선택된 행의 키, 아니면 빈 집합
 */
private fun selectedKeysOf(selection: ArchiveViewSelection): Set<ArchiveEntryKey> = when (selection) {
    ArchiveViewSelection.None, ArchiveViewSelection.Moving -> emptySet()
    is ArchiveViewSelection.MultiSelect -> selection.keys
}

/**
 * 선택 상태에 맞춰 드래그 선택을 시작하고 이번 드래그의 범위 선택 규칙을 정한다.
 * 기본 모드에서 시작하면 다중 선택으로 들어가 범위를 선택하고, 다중 선택 중에 시작하면 시작 행의 선택 여부에 따라 범위를 선택하거나 해제한다.
 * 이동 목적지를 찾는 중에는 시작하지 않는다 — 옮길 항목은 이미 꺼냈다.
 * @param selection 드래그를 시작할 때의 선택 상태
 * @param anchor 드래그를 시작한 행
 * @param onStartMultiSelect anchor를 선택한 채로 다중 선택으로 들어가는 콜백 — 기본 모드에서만 부른다
 * @return 범위 선택 규칙. 시작하지 않으면 null
 */
private fun startDragSelection(
    selection: ArchiveViewSelection,
    anchor: ArchiveEntryRow,
    onStartMultiSelect: (ArchiveEntryRow) -> Unit
): DragSelection<ArchiveEntryRow>? = when (selection) {
    ArchiveViewSelection.Moving -> null
    ArchiveViewSelection.None -> DragSelection.fresh(::archiveListKeyOf).also { onStartMultiSelect(anchor) }
    is ArchiveViewSelection.MultiSelect -> DragSelection.startingAt(anchor, selection.selected, ::archiveListKeyOf)
}
