package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.DownloadSource
import com.todokanai.composepracticenew.data.ftp.FtpOperationSessions
import com.todokanai.composepracticenew.data.ftp.FtpSessionManager
import com.todokanai.composepracticenew.data.ftp.FtpUri
import com.todokanai.composepracticenew.data.ftp.RemoteDeletionTarget
import com.todokanai.composepracticenew.data.ftp.TransferThrottles
import com.todokanai.composepracticenew.data.ftp.UploadSource
import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteStorageItem
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FtpRepositoryImpl @Inject internal constructor(
    private val sessions: FtpSessionManager,
    private val operationSessions: FtpOperationSessions,
    private val notices: OperationNoticeReporter,
    private val leftovers: LeftoverDiscarder,
    private val throttles: TransferThrottles
): RemoteConnectionRepository, RemoteConnectionController, RemoteSessionProvider, RemoteFileTransferRepository, RemoteFileMutationRepository {

    override val isConnecting: StateFlow<Boolean> = sessions.isConnecting

    override val connectionState: StateFlow<RemoteConnectionState> = sessions.connectionState

    override suspend fun connect(item: RemoteStorageItem): ConnectResult = sessions.connect(item)

    override suspend fun disconnect() { sessions.disconnect() }

    override suspend fun drop(): Boolean = sessions.drop()

    override fun current(): RemoteSession? = sessions.current()

    override suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) =
        operationSessions.withOperationSession(session) { parts ->
            parts.downloader(leftovers, throttles.download).download(items.map { DownloadSource(FtpUri(it.path), File(localDirPath, it.name).path, it.isDirectory) }, resolveConflict, onProgress)
        }

    override suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener) =
        operationSessions.withOperationSession(session) { parts ->
            parts.uploader(notices, throttles.upload).upload(items.map { UploadSource(it.path, FtpUri(remoteDirPath).child(it.name)) }, onProgress)
        }

    override suspend fun rename(session: RemoteSession, path: String, newName: EntryName) =
        sessions.withBrowsingSession(session) { parts -> FtpUri(path).let { from -> parts.executor.rename(from, from.sibling(newName.value)) } }

    override suspend fun delete(session: RemoteSession, items: List<FileHolderItem>, onProgress: ProgressListener) =
        operationSessions.withOperationSession(session) { parts ->
            parts.deletion.delete(items.map { RemoteDeletionTarget(FtpUri(it.path), it.name, it.isDirectory) }, onProgress)
        }

    override suspend fun makeDirectory(session: RemoteSession, parentPath: String, name: EntryName) =
        sessions.withBrowsingSession(session) { parts -> parts.executor.makeDirectory(FtpUri(parentPath).child(name.value)) }
}
