package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeRemoteConnection(
    private val result: ConnectResult = ConnectResult.Connected,
    state: RemoteConnectionState = RemoteConnectionState.Disconnected,
) : RemoteConnectionRepository {
    val connected = mutableListOf<RemoteStorageItem>()

    override val isConnecting: StateFlow<Boolean> = MutableStateFlow(false)
    override val connectionState: StateFlow<RemoteConnectionState> = MutableStateFlow(state)

    override suspend fun connect(item: RemoteStorageItem): ConnectResult {
        connected += item
        return result
    }

    override suspend fun disconnect() = Unit

    override suspend fun drop() = false
}

internal class FakeRootNavigator(private val failure: Exception? = null) : RemoteRootNavigator {
    val navigated = mutableListOf<RemoteStorageItem>()

    override suspend fun navigateToRoot(item: RemoteStorageItem) {
        navigated += item
        failure?.let { throw it }
    }
}

internal class FakeNavigator : FileNavigatorRepository {
    val navigated = mutableListOf<String>()

    override val currentPath: StateFlow<String?> = MutableStateFlow(null)
    override val listingRequest: StateFlow<ListingRequest?> = MutableStateFlow(null)
    override val directoryListing: StateFlow<DirectoryListing> = MutableStateFlow(DirectoryListing.NoPath)

    override suspend fun navigate(path: String): NavigateResult {
        navigated += path
        return NavigateResult.Navigated
    }

    override fun refresh() = Unit
}

internal class RecordingConnectFailureAlerts : ConnectFailureAlertReporter {
    val events = mutableListOf<ConnectFailureAlert?>()

    override fun report(alert: ConnectFailureAlert) {
        events += alert
    }

    override fun connectionStarted() {
        events += null
    }
}
