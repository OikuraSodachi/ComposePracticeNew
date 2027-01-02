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
            val sizes = plans.flatMap { it.fileSizes }
            val progress = ByteProgressTracker(sizes.sum(), sizes.size, onProgress)
            forEachCollectingFailures(plans, nameOf = { it.localFile.name }) { plan ->
                when (plan) {
                    is UploadPlan.Link -> IoResult.ItemFailed(FailureReason.UnsupportedLink())
                    is UploadPlan.SingleFile -> uploadFile(plan.localFile, plan.ftpPath, plan.size, progress)
                    is UploadPlan.Tree -> uploadDirectory(plan, progress)
                }
            }.onSuccess { progress.reportComplete() }
        }

    private fun uploadPlanOf(source: UploadSource): UploadPlan {
        val localFile = File(source.localPath)
        val ftpPath = source.remotePath.serverPath
        return when (localFile.entryKind) {
            LocalEntryKind.LINK -> UploadPlan.Link(localFile)
            LocalEntryKind.DIRECTORY -> UploadPlan.Tree(localFile, ftpPath, localFile.localTreeTopDown().map { plannedEntryOf(it) }.toList())
            LocalEntryKind.FILE -> UploadPlan.SingleFile(localFile, ftpPath, localFile.length())
        }
    }

    private fun plannedEntryOf(entry: LocalTreeEntry): PlannedEntry {
        val isCounted = uploadActionOf(entry.kind) == UploadAction.UploadFile && entry.file.isFile
        return PlannedEntry(entry.file, entry.kind, countedSize = if (isCounted) entry.file.length() else null)
    }

    private class PlannedEntry(val file: File, val kind: LocalTreeEntryKind, val countedSize: Long?)

    private sealed interface UploadPlan {
        val localFile: File

        val fileSizes: List<Long>

        class Link(override val localFile: File) : UploadPlan {
            override val fileSizes: List<Long> get() = emptyList()
        }

        class SingleFile(override val localFile: File, val ftpPath: String, val size: Long) : UploadPlan {
            override val fileSizes: List<Long> get() = listOf(size)
        }

        class Tree(override val localFile: File, val ftpPath: String, val entries: List<PlannedEntry>) : UploadPlan {
            override val fileSizes: List<Long> get() = entries.mapNotNull { it.countedSize }
        }
    }

    private suspend fun uploadFile(
        localFile: File,
        ftpPath: String,
        plannedSize: Long?,
        progress: ByteProgressTracker
    ): IoResult<Unit> = progress.passingOverRestOnFailure(localFile.name, plannedSize) {
        progress.startFile()
        val fileBytes = localFile.length()
        uploadingFrom(localFile) { input ->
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
            onBlocked = { blocked -> blocked.countedSize?.let { progress.passOverFile(blocked.file.name, it) } }
        ) { planned ->
            val entry = planned.file
            val relativePath = localDir.slashRelativePathOf(entry)
            val entryFtpPath = if (relativePath.isEmpty()) ftpPath else "$ftpPath/$relativePath"
            when (val action = uploadActionOf(planned.kind)) {
                is UploadAction.Skip -> IoResult.ItemFailed(action.reason)
                UploadAction.CreateDirectory -> ensureDirectory(entryFtpPath)
                UploadAction.UploadFile -> uploadFile(entry, entryFtpPath, planned.countedSize, progress)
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

    private suspend fun uploadingFrom(localFile: File, upload: suspend (LocalEndInputStream) -> IoResult<Unit>): IoResult<Unit> {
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
        input: LocalEndInputStream,
        onChunk: (Int) -> Unit,
        onAcked: suspend () -> Unit
    ): IoResult.SingleResult<Unit> {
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

internal class UploadSource(val localPath: String, val remotePath: FtpUri)
