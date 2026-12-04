package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.DefaultDispatcher
import com.todokanai.composepracticenew.di.RemoteNavigator
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.ListingUiStateMapper
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 원격 파일 목록 화면의 UI 상태, 네비게이션, 원격 파일 조작(이름변경·삭제·새폴더)을 관리하는 ViewModel.
 * 이 화면은 연결된 원격 세션이 있을 때만 존재하며, 연결하지 않는다.
 * 다운로드·업로드 실행은 FileTransferCoordinatorViewModel이 맡는다.
 * @param fileNavigatorUseCase 원격 디렉터리 탐색 상태를 제공하는 UseCase
 * @param sortModeUseCase 정렬 기준을 조회·저장하는 UseCase
 * @param remoteFileOperationUseCase 원격 파일 조작을 실행하는 UseCase
 * @param connectionStateUseCase 원격 연결 상태(끊김 포함)를 제공하는 UseCase
 * @param conflictCheckUseCase 이름 변경 시 같은 이름 항목과의 겹침을 판정하는 UseCase
 * @param folderNames 새 폴더 다이얼로그의 기본 이름 제공자
 * @param defaultDispatcher 목록의 날짜·크기 포맷을 메인 스레드 밖에서 할 디스패처
 */
@HiltViewModel
class RemoteFileListViewModel @Inject constructor(
    @RemoteNavigator private val fileNavigatorUseCase: FileNavigatorUseCase,
    sortModeUseCase: SortModeUseCase,
    private val remoteFileOperationUseCase: RemoteFileOperationUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    folderNames: NewFolderNameDefaults,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /**
     * 이 화면이 보여 줄 연결된 원격 세션이 없으면 true. 세션이 끊긴 경우(서버 측 종료·idle timeout 등)와,
     * 연결 없이 이 화면이 만들어진 경우(프로세스가 종료된 뒤 복원된 원격 화면, 세션을 확인한 뒤 이동하기 전에 끊긴 원격 작업 진행 알림 진입)가 해당한다.
     * 상태로 보므로, 이 화면을 떠나 있는 동안 끊긴 경우에도 돌아왔을 때 true다.
     */
    val noSession: StateFlow<Boolean> = connectionStateUseCase.connectionState
        .map(::isWithoutSession)
        .stateIn(viewModelScope, SharingStarted.Eagerly, isWithoutSession(connectionStateUseCase.connectionState.value))

    /** [state]에 연결된 원격 세션이 없는지 판별한다. 연결 시도는 이 화면 밖(저장소 화면)에서만 하므로 연결 중인 상태를 따로 기다리지 않는다. */
    private fun isWithoutSession(state: RemoteConnectionState): Boolean = state !is RemoteConnectionState.Connected

    /**
     * 원격 파일 목록 화면에 필요한 UI 상태를 담는 클래스.
     * @param listing 현재 원격 디렉터리의 목록 상태(조회 중·완료·실패)
     */
    data class UiState(
        val listing: ListingUiState = ListingUiState.NoPath
    )

    /** 현재 원격 디렉터리의 목록 상태를 화면 표시용으로 바꾼 UI 상태. */
    val uiState: StateFlow<UiState> = flow {
        // 수집마다 변환기를 새로 만든다 — 변환기는 직전 변환 결과를 기억하므로 하나의 수집 코루틴 안에서만 써야 한다
        val mapper = ListingUiStateMapper(isLocalFile = false)
        emitAll(fileNavigatorUseCase.listing.map { listing -> UiState(mapper.map(listing)) })
    }
        .flowOn(defaultDispatcher) // 항목 수에 비례하는 날짜·크기 포맷을 메인 스레드 밖에서 수행
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState()
        )

    /** 경로 breadcrumb 상태와 그 항목으로의 이동. */
    val dirTreeStateHolder = DirTreeStateHolder(fileNavigatorUseCase, viewModelScope)

    /** 정렬 기준의 노출과 변경. */
    val sortModeStateHolder = SortModeStateHolder(sortModeUseCase, viewModelScope)

    /** 현재 원격 디렉터리의 목록을 다시 조회한다. 목록 조회 실패 화면의 다시 시도에 쓴다. */
    fun retryListing() = fileNavigatorUseCase.refresh()

    /** [folder]로 이동한다. 원격은 폴더만 열며, 열지는 선택 모드 규칙(clickActionOf)이 정한다. */
    fun openFolder(folder: FileHolderItem) {
        viewModelScope.launch {
            fileNavigatorUseCase.setPath(folder.path)
        }
    }

    /**
     * 상위 디렉터리로 이동한다. 루트이면 leaveScreen을 호출한다.
     * 화면을 떠난 뒤 어디로 가는지(저장소 또는 로컬 목록)는 이 화면에 들어온 경로가 만든 백스택이 정한다.
     */
    fun onBackPressed(leaveScreen: () -> Unit) {
        viewModelScope.launch {
            fileNavigatorUseCase.navigateBack(leaveScreen)
        }
    }

    /** 이름 변경의 검증·충돌 판정·덮어쓰기 확인 대기와 새 폴더의 대상 폴더·이름 제안·검증. */
    val entryNaming = EntryNamingStateHolder(
        validateEntryName = remoteFileOperationUseCase::validateEntryName,
        renameOverwriteOf = remoteFileOperationUseCase::renameOverwriteOf,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
        folderNames = folderNames,
    )

    /**
     * selection의 항목 하나를 newName으로 이름 변경한다. 겹침 판정과 덮어쓰기 확인 요청은 [entryNaming]이 한다.
     * 확인 후 덮어쓰는지는 [RemoteFileOperationUseCase.renameOverwriteOf]에 따른다. 규칙을 위반한 이름이면 UseCase가 거부하고 오류를 알린다.
     * @param selection 원격 화면의 선택에서 꺼낸 한 항목
     * @param newName 변경할 새 이름
     */
    fun onRename(selection: SubmittedItem, newName: String) {
        val item = selection.item
        entryNaming.requestRename(item, newName) { _ ->
            remoteFileOperationUseCase.renameRemote(
                path = item.path,
                newName = newName,
                onRefresh = { fileNavigatorUseCase.refresh() }
            )
        }
    }

    /**
     * selection의 항목을 원격 서버에서 하나의 작업으로 삭제한다.
     * @param selection 원격 화면의 선택에서 꺼낸 삭제할 원격 파일 또는 디렉터리 항목
     */
    fun onDelete(selection: SubmittedSelection) {
        val items = selection.items
        if (items.isEmpty()) return
        remoteFileOperationUseCase.deleteRemote(
            targets = items.map { it.toDomain() },
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    /**
     * [target] 원격 폴더 아래에 dirName 이름의 새 디렉터리를 생성한다. 규칙을 위반한 이름이면 UseCase가 거부하고 오류를 알린다.
     * @param target 다이얼로그를 연 때 정한 대상 폴더 — [EntryNamingStateHolder.validateNewFolderName]이 판정한 것과 같은 폴더
     * @param dirName 생성할 디렉터리 이름
     */
    fun onMakeDirectory(target: String, dirName: String) {
        remoteFileOperationUseCase.makeDirectoryRemote(
            parentPath = target,
            dirName = dirName,
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }
}
