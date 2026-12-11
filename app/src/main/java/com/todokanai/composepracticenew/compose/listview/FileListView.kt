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
import androidx.compose.runtime.saveable.rememberSaveable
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

/** 스크롤바 터치 영역 너비 — Material 최소 터치 타겟(48dp), thumb 시각 너비(8dp)와 별개 */
private val ScrollbarTouchTargetWidth = 48.dp

/**
 * 파일 목록 행의 LazyColumn 키. 드래그 선택(dragSelectGesture)이 손가락 아래 행을 이 키로 찾으므로 목록과 제스처가 함께 쓴다.
 * @return 항목의 경로 — 목록 안에서 항목마다 하나다
 */
internal fun fileListKeyOf(item: FileHolderItem): Any = item.path

/**
 * 목록(FileListView)을 화면에서 빼는 분기보다 위인 화면 단위에서 불러야 한다 — 그래야 목록이 잠시 빠졌다 돌아와도 같은 경로면 위치가 남는다.
 */
@Composable
fun rememberListingScrollState(listing: ListingUiState): LazyListState {
    val listedPath = (listing as? ListingUiState.Loaded)?.key?.path
    return rememberSaveable(listedPath, saver = LazyListState.Saver) { LazyListState() }
}

/**
 * 길게 누르기는 행이 아니라 목록(dragSelectGesture)만 받는다.
 * @param listState 목록이 화면에서 빠져도 위치가 남도록 [rememberListingScrollState]로 만든 것을 받는다
 * @param contentPadding 목록 위에 겹친 하단 버튼의 높이를 받아, 마지막 행과 스크롤바 끝이 버튼에 가리지 않게 한다
 */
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
    onStartMultiSelect: (FileHolderItem) -> Unit,
    onReplaceSelection: (List<FileHolderItem>) -> Unit,
    addToList: (FileHolderItem) -> Unit,
    removeFromList: (FileHolderItem) -> Unit
) {
    val typeIcons = rememberTypeIcons()

    // selectedList 함수를 키로 — 함수가 바뀌면 새 출처를 추적해야 하므로 재생성. derivedStateOf는 selectedList()가 읽는 선택 목록 State를 추적하며,
    // 이 컴포저블 본문에서는 .value를 읽지 않으므로 선택 변경이 목록 전체 리컴포지션을 일으키지 않는다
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
                startSelection = { anchor -> startDragSelection(selectMode, anchor, selectedList, onStartMultiSelect) },
                onReplaceSelection = onReplaceSelection
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = contentPadding
        ) {
            items(fileHolderItemList, key = ::fileListKeyOf) { fileHolderItem ->

                // path·selectedPathsState를 키로 — 행 재사용 또는 출처 교체 시 재생성. selectedPathsState를 추적하되 이 행의 선택 여부가 실제로 바뀔 때만 item 스코프를 무효화한다
                val isSelected by remember(fileHolderItem.path, selectedPathsState) {
                    derivedStateOf { fileHolderItem.path in selectedPathsState.value }
                }

                FileHolder(
                    modifier = Modifier,
                    file = fileHolderItem,
                    isSelected = isSelected,
                    typeIcons = typeIcons,
                    childCount = childCounts?.takeIf { fileHolderItem.isDirectory }?.let { childCountOf(it, fileHolderItem) },
                    // Strong Skipping이 캡처값 기준으로 람다를 memoize하므로 수동 remember 불필요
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
        // 스크롤바 전용 strip — 오른쪽 끝만 커버하여 목록 터치 이벤트와 hit-testing 충돌 없음. 목록 안쪽 여백만큼 줄여 끝까지 스크롤했을 때 thumb가 겹친 버튼 뒤로 가지 않게 한다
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
    onStartMultiSelect: (FileHolderItem) -> Unit
): DragSelection<FileHolderItem>? = when (selectMode) {
    SelectMode.Default -> DragSelection.fresh(::fileListKeyOf).also { onStartMultiSelect(anchor) }
    SelectMode.MultiSelect -> DragSelection.startingAt(anchor, selectedList(), ::fileListKeyOf)
    is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy, is SelectMode.Upload -> null
}

@Composable
private fun childCountOf(childCounts: ChildCountSource, directory: FileHolderItem): ChildCountInfo =
    // childCounts·directory 키(값 비교) — 정렬 변경 등으로 같은 조회 결과의 항목이 새로 만들어져도 키가 같아 구독을 이어 가고,
    // 행은 경로 키로 새 조회 결과에서도 재사용되므로 조회 결과가 바뀌면 구독 상태를 새로 만들어 이전 결과에서 센 값이 새 결과의 값으로 보이지 않게 한다
    key(childCounts, directory) {
        // 키 블록 안에서 1회 생성 — 리컴포지션마다 Flow를 새로 만들면 구독을 다시 시작한다
        val count = remember { childCounts.countOf(directory) }
        count.collectAsStateWithLifecycle(initialValue = childCounts.currentOf(directory)).value
    }
