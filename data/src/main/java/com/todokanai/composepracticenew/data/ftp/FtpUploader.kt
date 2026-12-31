package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalEntryKind
import com.todokanai.composepracticenew.datasource.LocalTreeEntry
import com.todokanai.composepracticenew.datasource.LocalTreeEntryKind
import com.todokanai.composepracticenew.datasource.entryKind
import com.todokanai.composepracticenew.datasource.isAncestorOf
import com.todokanai.composepracticenew.datasource.localIo
import com.todokanai.composepracticenew.datasource.finishingOnIo
import com.todokanai.composepracticenew.datasource.localTreeTopDown
import com.todokanai.composepracticenew.datasource.slashRelativePathOf
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.LeftoverCause
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.onSuccess
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import java.io.File
import java.io.InputStream
import com.todokanai.composepracticenew.repository.ProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher

class FtpUploader internal constructor(
    private val session: FtpCommandSession,
    private val dataCommands: DataCommandRunner,
    private val notices: OperationNoticeReporter,
    private val throttle: TransferThrottle,
    private val ioDispatcher: CoroutineDispatcher
) {

    internal suspend fun upload(sources: List<UploadSource>, onProgress: ProgressListener): IoResult<Unit> =
        finishingOnIo(ioDispatcher) {
            val plans = sources.map { uploadPlanOf(it) }
            val files = plans.flatMap { it.files }
            val progress = ByteProgressTracker(files.sumOf { it.length() }, files.size, onProgress)
            forEachCollectingFailures(plans, nameOf = { it.localFile.name }) { plan ->
                when (plan) {
                    is UploadPlan.Link -> IoResult.ItemFailed(FailureReason.UnsupportedLink())
                    is UploadPlan.SingleFile -> uploadFile(plan.localFile, plan.ftpPath, progress)
                    is UploadPlan.Tree -> uploadDirectory(plan, progress)
                }
            }.onSuccess { progress.reportComplete() }
        }

    private fun uploadPlanOf(source: UploadSource): UploadPlan {
        val localFile = File(source.localPath)
        val ftpPath = source.remotePath.serverPath
        return when (localFile.entryKind) {
            LocalEntryKind.LINK -> UploadPlan.Link(localFile)
            LocalEntryKind.DIRECTORY -> UploadPlan.Tree(localFile, ftpPath, localFile.localTreeTopDown().toList())
            LocalEntryKind.FILE -> UploadPlan.SingleFile(localFile, ftpPath)
        }
    }

    private sealed interface UploadPlan {
        val localFile: File

        val files: List<File>

        class Link(override val localFile: File) : UploadPlan {
            override val files: List<File> get() = emptyList()
        }

        class SingleFile(override val localFile: File, val ftpPath: String) : UploadPlan {
            override val files: List<File> get() = listOf(localFile)
        }

        class Tree(override val localFile: File, val ftpPath: String, val entries: List<LocalTreeEntry>) : UploadPlan {
            override val files: List<File> get() = entries.filter { it.isCountedFile }.map { it.file }
        }
    }

    private suspend fun uploadFile(
        localFile: File,
        ftpPath: String,
        progress: ByteProgressTracker
    ): IoResult<Unit> {
        progress.startFile()
        val fileBytes = localFile.length()
        return uploadingFrom(localFile) { input ->
            session.withConnectedClient { client ->
                uploadOne(
                    client, ftpPath, input,
                    onChunk = { bytesRead -> progress.addBytes(bytesRead.toLong(), localFile.name, fileBytes) },
                    onAcked = { progress.onFileCompleted(localFile.name, fileBytes) }
                )
            }
        }
    }

    private suspend fun uploadDirectory(plan: UploadPlan.Tree, progress: ByteProgressTracker): IoResult<Unit> {
        val localDir = plan.localFile
        val ftpPath = plan.ftpPath
        return forEachCollectingFailures(
            plan.entries,
            nameOf = { localDir.slashRelativePathOf(it.file) },
            isBlockedBy = { entry, failed -> failed.kind == LocalTreeEntryKind.Directory && failed.file.isAncestorOf(entry.file) },
            onBlocked = { if (it.isCountedFile) progress.passOverFile(it.file.name, it.file.length()) }
        ) { treeEntry ->
            val entry = treeEntry.file
            val relativePath = localDir.slashRelativePathOf(entry)
            val entryFtpPath = if (relativePath.isEmpty()) ftpPath else "$ftpPath/$relativePath"
            when (val action = uploadActionOf(treeEntry.kind)) {
                is UploadAction.Skip -> IoResult.ItemFailed(action.reason)
                UploadAction.CreateDirectory -> ensureDirectory(entryFtpPath)
                UploadAction.UploadFile -> uploadFile(entry, entryFtpPath, progress)
            }
        }
    }

    private suspend fun ensureDirectory(ftpPath: String): IoResult<Unit> =
        session.withConnectedClient { client ->
            finishingOnIo(ioDispatcher) {
                if (client.makeDirectory(ftpPath)) {
                    IoResult.Done
                } else {
                    val refused = FtpReplyRules.refusal(FtpCommand.MKD, client.getReplyString())
                    if (client.changeDirectory(ftpPath)) IoResult.Done else refused
                }
            }
        }

    private suspend fun uploadingFrom(localFile: File, upload: suspend (InputStream) -> IoResult<Unit>): IoResult<Unit> {
        val input = localIo(describe = { FailureReason.TransferFailed(it.message) }) { IoResult.Success(LocalEndInputStream(localFile.inputStream())) }.valueOr { return it }
        return try {
            upload(input)
        } finally {
            runCatching { input.close() }
        }
    }

    private suspend fun uploadOne(
        client: FtpCommandClient,
        ftpPath: String,
        input: InputStream,
        onChunk: (Int) -> Unit,
        onAcked: suspend () -> Unit
    ): IoResult<Unit> {
        val outcome = try {
            dataCommands.run(client, DataStreamRequest.Store(ftpPath)) { stream -> pump(input, stream, throttle, onChunk) }
        } catch (e: CancellationException) {
            discardCancelledUpload(client, ftpPath)
            throw e
        }
        return transferResult(client, outcome, onAcked)
    }

    private suspend fun discardCancelledUpload(client: FtpCommandClient, ftpPath: String) {
        val cause = when (val cleanup = dataCommands.cleanUpAfterCancel(client) { client.deleteFile(ftpPath) }) {
            CancelCleanup.Done -> return
            is CancelCleanup.Refused -> LeftoverCause.Refused(cleanup.reply.trim())
            CancelCleanup.SessionEnded -> LeftoverCause.SessionEnded
        }
        notices.report(NoticeMessage.Leftover(ftpPath, cause))
    }
}

private val LocalTreeEntry.isCountedFile: Boolean get() = uploadActionOf(kind) == UploadAction.UploadFile && file.isFile

internal class UploadSource(val localPath: String, val remotePath: FtpUri)
