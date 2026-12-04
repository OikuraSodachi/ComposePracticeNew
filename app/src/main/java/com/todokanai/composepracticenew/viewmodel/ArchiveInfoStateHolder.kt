package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.archiveSelectionSummaryOf
import com.todokanai.composepracticenew.ui.model.archiveSizeInfoOf
import com.todokanai.inputpolicy.LatestLauncher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * 압축 파일 내용 보기에서 다중 선택으로 고른 항목의 정보 다이얼로그 상태와 그 크기 계산을 맡는다. ViewModel이 구성으로 보유하고 화면이 멤버를 직접 쓴다.
 * 정보는 내용 보기가 읽어 둔 목록으로 만든다 — 압축 파일을 다시 읽지 않는다.
 * @param scope 크기 계산을 실행할 스코프 — 화면 ViewModel의 viewModelScope
 * @param defaultDispatcher 고른 항목의 크기 합 계산을 메인 스레드 밖에서 할 디스패처
 * @param archiveName 위치의 첫 부분으로 보일 압축 파일 이름
 * @param folderNames 지금 폴더(루트부터의 이름들)를 돌려주는 함수
 * @param loadedFolder 다 읽은 목록에서 폴더 이름들(루트부터)이 가리키는 폴더를 돌려주는 함수. 목록을 다 읽지 않았거나 폴더가 없으면 null
 * @param selectedKeys 다중 선택으로 고른 항목의 키를 돌려주는 함수. 다중 선택이 아니면 null
 */
class ArchiveInfoStateHolder(
    scope: CoroutineScope,
    private val defaultDispatcher: CoroutineDispatcher,
    private val archiveName: String,
    private val folderNames: () -> List<String>,
    private val loadedFolder: (names: List<String>) -> ArchiveFolder?,
    private val selectedKeys: () -> Set<ArchiveEntryKey>?,
) {

    /** [summary]의 변경 가능한 원본. */
    private val _summary = MutableStateFlow<SelectionSummary?>(null)

    /** 정보 다이얼로그에 표시할 고른 항목의 요약. null이면 다이얼로그를 표시하지 않는다. 열 때의 목록으로 만든 값이라, 그 뒤 목록을 다시 읽어도 바뀌지 않는다. */
    val summary: StateFlow<SelectionSummary?> = _summary.asStateFlow()

    /** 표시 중인 정보의 크기 계산(Latest 프리셋). 다시 열면 앞 계산을 취소하고, 닫으면 취소한다. */
    private val loading = LatestLauncher(scope)

    /**
     * 다중 선택으로 고른 항목의 정보 다이얼로그를 열고, 크기는 메인 스레드 밖에서 구해 채운다. 다시 열면 앞 크기 계산을 취소한다.
     * 선택은 비우지 않는다. 비어 있으면 개수 0을 보인다. 다중 선택이 아니거나 목록을 다 읽지 않았으면 아무것도 하지 않는다.
     */
    fun show() {
        val keys = selectedKeys() ?: return
        val names = folderNames()
        val folder = loadedFolder(names) ?: return
        val selected = folder.entries.filter { it.key in keys }
        _summary.value = archiveSelectionSummaryOf(selected, archiveName, names)
        loading.launch {
            // 고른 폴더 아래 모든 항목을 훑으므로 큰 압축 파일에서도 화면이 끊기지 않도록 메인 스레드 밖에서 센다
            val size = withContext(defaultDispatcher) { archiveSizeInfoOf(selected) }
            _summary.update { it?.withSize(size) }
        }
    }

    /** 정보 다이얼로그를 닫고 진행 중인 크기 계산을 취소한다. */
    fun dismiss() {
        loading.cancel()
        _summary.value = null
    }
}
