package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.StorageHolderItem
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.remoteStorageListFailureTextOf
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import com.todokanai.composepracticenew.usecase.StorageVolumeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StorageViewModel @Inject constructor(
    storageVolumeUseCase: StorageVolumeUseCase,
    remoteStorageUseCase: RemoteStorageUseCase,
    remoteConnectionUseCase: RemoteConnectionUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    localNavigator: FileNavigatorUseCase,
    connectFailureReportUseCase: ConnectFailureReportUseCase,
    writeFailureReportUseCase: RemoteStorageWriteFailureReportUseCase
) : ViewModel() {

    data class UiState(
        val storageList: List<StorageHolderItem> = emptyList(),
        val remoteStorageList: RemoteStorageListState = RemoteStorageListState.Loaded(emptyList())
    )

    sealed interface RemoteStorageListState {
        val lastLoaded: List<RemoteStorageItem>

        data class Loaded(val items: List<RemoteStorageItem>) : RemoteStorageListState {
            override val lastLoaded: List<RemoteStorageItem> get() = items
        }

        data class Failed(val text: UiText, override val lastLoaded: List<RemoteStorageItem>) : RemoteStorageListState
    }

    val opening = StorageOpeningStateHolder(
        scope = viewModelScope,
        remoteConnectionUseCase = remoteConnectionUseCase,
        connectionStateUseCase = connectionStateUseCase,
        localNavigator = localNavigator,
        connectFailureReportUseCase = connectFailureReportUseCase,
    )

    val remoteStorageEditor = RemoteStorageEditor(
        scope = viewModelScope,
        remoteStorageUseCase = remoteStorageUseCase,
        writeFailureReportUseCase = writeFailureReportUseCase,
        isOpeningTaskRunning = opening.isOpeningTaskRunning::value,
    )

    private var heldRemoteList: RemoteStorageListState = RemoteStorageListState.Loaded(emptyList())

    private val remoteList = flow {
        emitAll(
            remoteStorageUseCase.getAll()
                .scan(heldRemoteList, ::nextRemoteList)
                .drop(1)
                .onEach { heldRemoteList = it }
        )
    }

    private fun nextRemoteList(previous: RemoteStorageListState, listing: RemoteStorageListing): RemoteStorageListState = when (listing) {
        is RemoteStorageListing.Loaded -> RemoteStorageListState.Loaded(listing.items.map { RemoteStorageItem.from(it) })
        is RemoteStorageListing.Failed -> RemoteStorageListState.Failed(remoteStorageListFailureTextOf(listing.reason), previous.lastLoaded)
    }

    val uiState: StateFlow<UiState> = combine(
        storageVolumeUseCase.storageList,
        remoteList
    ) { storageList, remoteStorageList ->
        UiState(
            storageList = storageList.map { StorageHolderItem.from(it) },
            remoteStorageList = remoteStorageList
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState()
    )
}
