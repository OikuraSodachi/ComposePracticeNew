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
        val remoteStorageList: RemoteStorageListDisplay = RemoteStorageListDisplay.Loaded(emptyList()),
        val lastLoadedRemoteStorageList: List<RemoteStorageItem> = emptyList()
    )

    sealed interface RemoteStorageListDisplay {
        data class Loaded(val items: List<RemoteStorageItem>) : RemoteStorageListDisplay

        data class Failed(val text: UiText) : RemoteStorageListDisplay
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

    private var heldRemoteList = RemoteList(RemoteStorageListDisplay.Loaded(emptyList()), emptyList())

    private val remoteList = flow {
        emitAll(
            remoteStorageUseCase.getAll()
                .scan(heldRemoteList, ::nextRemoteList)
                .drop(1)
                .onEach { heldRemoteList = it }
        )
    }

    private fun nextRemoteList(previous: RemoteList, listing: RemoteStorageListing): RemoteList = when (listing) {
        is RemoteStorageListing.Loaded -> listing.items.map { RemoteStorageItem.from(it) }.let { items ->
            RemoteList(display = RemoteStorageListDisplay.Loaded(items), lastLoaded = items)
        }
        is RemoteStorageListing.Failed -> previous.copy(display = RemoteStorageListDisplay.Failed(remoteStorageListFailureTextOf(listing.reason)))
    }

    val uiState: StateFlow<UiState> = combine(
        storageVolumeUseCase.storageList,
        remoteList
    ) { storageList, remote ->
        UiState(
            storageList = storageList.map { StorageHolderItem.from(it) },
            remoteStorageList = remote.display,
            lastLoadedRemoteStorageList = remote.lastLoaded
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState()
    )

    private data class RemoteList(val display: RemoteStorageListDisplay, val lastLoaded: List<RemoteStorageItem>)
}
