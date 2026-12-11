package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.ListingUiStateMapper
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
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
 * 로컬 파일 목록 화면의 탐색·목록 상태와 로컬 파일 작업을 담당하는 ViewModel.
 * @param itemOpener 항목 열기 — 내용을 볼 수 있는 압축 파일은 내용 보기 화면으로 가라는 요청([LocalItemOpener.archiveViewRequest])을 낸다
 * @param folderNames 새 폴더 다이얼로그의 기본 이름 제공자
 * @param ioDispatcher 목록 변환(항목마다 URI 문자열화)을 메인 스레드 밖에서 할 디스패처
 */
@HiltViewModel
class FileListViewModel @Inject constructor(
    private val fileNavigatorUseCase: FileNavigatorUseCase,
    val itemOpener: LocalItemOpener,
    sortModeUseCase: SortModeUseCase,
    private val localFileOperationUseCase: LocalFileOperationUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    folderNames: NewFolderNameDefaults,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    data class UiState(
        val listing: ListingUiState = ListingUiState.NoPath
    )

    val uiState: StateFlow<UiState> = flow {
        // 수집마다 변환기를 새로 만든다 — 변환기는 직전 변환 결과를 기억하므로 하나의 수집 코루틴 안에서만 써야 한다
        val mapper = ListingUiStateMapper(isLocalFile = true)
        emitAll(fileNavigatorUseCase.listing.map { listing -> UiState(mapper.map(listing)) })
    }
        .flowOn(ioDispatcher) // 항목마다 File().toUri() 문자열화 비용 → 메인 스레드 밖으로 오프로딩
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState()
        )

    val sortModeStateHolder = SortModeStateHolder(sortModeUseCase, viewModelScope)

    val dirTreeStateHolder = DirTreeStateHolder(fileNavigatorUseCase, viewModelScope)

    val entryNaming = EntryNamingStateHolder(
        validateEntryName = localFileOperationUseCase::validateEntryName,
        renameOverwriteOf = localFileOperationUseCase::renameOverwriteOf,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
        folderNames = folderNames,
    )

    fun canUnzip(items: List<FileHolderItem>): Boolean = localFileOperationUseCase.canUnzip(items.map { it.toDomain() })

    val archiveNaming = ArchiveNaming(
        validateArchiveName = localFileOperationUseCase::validateArchiveName,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
    )

    /**
     * [target] 폴더에 [name] 이름의 새 폴더를 생성한다.
     * @param target 다이얼로그를 연 때 정한 대상 폴더 — [EntryNamingStateHolder.validateNewFolderName]이 판정한 것과 같은 폴더
     */
    fun newFolder(target: String, name: String) {
        localFileOperationUseCase.makeDirectory(
            parentPath = target,
            name = name,
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    fun retryListing() = fileNavigatorUseCase.refresh()

    /** 상위 디렉터리로 이동한다. 상위 경로가 없으면(로컬은 저장소 볼륨 루트) 아무것도 하지 않는다 — 뒤로가기로 로컬 목록을 나가지 않는다(#90). */
    fun onBackPressed() {
        viewModelScope.launch {
            fileNavigatorUseCase.navigateBack(toRoot = {})
        }
    }

    fun openItem(selected: FileHolderItem) {
        viewModelScope.launch { itemOpener.open(selected) }
    }

    /**
     * 확인한 [mode] 작업을 현재 경로에 실행한다. 같은 이름의 항목은 작업이 그 항목을 쓰려 할 때 묻는다(전역 충돌 질문).
     * 현재 경로가 없으면 실행할 곳이 없으므로 아무것도 하지 않는다.
     * @param selection 로컬 화면의 선택에서 꺼낸 작업 대상
     */
    fun requestConfirm(selection: SubmittedSelection, mode: SelectMode.LocalOperation) {
        val destPath = fileNavigatorUseCase.currentPath.value ?: return
        val targets = selection.items.mapTo(LinkedHashSet()) { it.path }
        val onRefresh: suspend () -> Unit = { fileNavigatorUseCase.refresh() }
        when (mode) {
            SelectMode.LocalOperation.Copy -> localFileOperationUseCase.copy(targets, destPath, onRefresh)
            SelectMode.LocalOperation.Move -> localFileOperationUseCase.move(targets, destPath, onRefresh)
            SelectMode.LocalOperation.Unzip -> localFileOperationUseCase.unzip(targets, destPath, ExtractLayout.IntoArchiveFolder, onRefresh)
            SelectMode.LocalOperation.UnzipHere -> localFileOperationUseCase.unzip(targets, destPath, ExtractLayout.IntoDestination, onRefresh)
        }
    }

    /**
     * selection의 파일들을 [folder]에 [name]+[ArchiveNaming.format]의 확장자 이름의 아카이브로 압축한다.
     * @param selection 로컬 화면의 선택에서 꺼낸 압축할 항목
     * @param folder 다이얼로그를 연 때 [ArchiveNaming.folderOf]로 정한 폴더 — [ArchiveNaming.validateName]이 판정한 것과 같은 폴더
     * @param name 압축 파일 이름(확장자 제외)
     * @param password 압축 파일에 걸 비밀번호(AES-256). null이면 비밀번호 없이 만든다
     */
    fun compress(selection: SubmittedSelection, folder: String, name: String, password: String?) {
        val targets = selection.items.map { it.path }.toSet()
        localFileOperationUseCase.compress(
            files = targets,
            parentPath = folder,
            name = name,
            format = archiveNaming.format,
            password = password,
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    fun rename(selection: SubmittedItem, name: String) {
        val item = selection.item
        entryNaming.requestRename(item, name) { overwrite ->
            localFileOperationUseCase.rename(
                path = item.path,
                newName = name,
                overwrite = overwrite,
                onRefresh = { fileNavigatorUseCase.refresh() }
            )
        }
    }

    fun delete(selection: SubmittedSelection) {
        localFileOperationUseCase.delete(
            files = selection.items.mapTo(LinkedHashSet()) { it.path },
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

}
