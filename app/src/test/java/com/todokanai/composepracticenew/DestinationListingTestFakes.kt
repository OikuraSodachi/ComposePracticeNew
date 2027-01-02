package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.FileLaunchResult
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.FileLauncher
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.usecase.CancelOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow

internal class RecordingTransferRepository : RemoteFileTransferRepository {
    val calls = mutableListOf<String>()
    override suspend fun download(session: RemoteSession, items: List<com.todokanai.composepracticenew.model.FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit> {
        items.forEach { calls += "download ${it.path}" }
        return IoResult.Done
    }
    override suspend fun upload(session: RemoteSession, items: List<com.todokanai.composepracticenew.model.FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener): IoResult<Unit> {
        items.forEach { calls += "upload ${it.path}" }
        return IoResult.Done
    }
}

internal object FixedMessages : NewFolderNameDefaults {
    override val defaultNewFolderName = "새 폴더"
}

internal class FakeConnectionRepository : RemoteConnectionRepository, RemoteConnectionController {
    override val isConnecting = MutableStateFlow(false)
    override val connectionState = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.Connected("server"))
    override suspend fun connect(item: RemoteStorageItem): ConnectResult {
        connectionState.value = RemoteConnectionState.Connected(item.name)
        return ConnectResult.Connected
    }
    override suspend fun disconnect() { connectionState.value = RemoteConnectionState.Disconnected }
    override suspend fun drop(): Boolean {
        if (connectionState.value !is RemoteConnectionState.Connected) return false
        connectionState.value = RemoteConnectionState.Lost
        return true
    }
}

internal fun idleCancelOperationUseCase() =
    CancelOperationUseCase(FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, RecordingOperationNotices(), GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, CoroutineScope(Job())))

internal class RecordingFileLauncher : FileLauncher {
    val launched = mutableListOf<String>()

    override fun launch(path: String): FileLaunchResult {
        launched += path
        return FileLaunchResult.Launched
    }
}

internal object NoOpRootNavigator : RemoteRootNavigator {
    override suspend fun navigateToRoot(item: RemoteStorageItem) {}
}

internal object NoOpFailureAlerts : ConnectFailureAlertReporter {
    override fun report(alert: ConnectFailureAlert) {}
}

internal object NoOpAttemptListener : ConnectAttemptListener {
    override fun connectionStarted() {}
}
