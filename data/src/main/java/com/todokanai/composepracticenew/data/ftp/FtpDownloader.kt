package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.datasource.FileReservation
import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.datasource.WriteSlot
import com.todokanai.composepracticenew.datasource.createDirectories
import com.todokanai.composepracticenew.datasource.createDirectoryResolving
import com.todokanai.composepracticenew.datasource.finishingOnIo
import com.todokanai.composepracticenew.datasource.localIo
import com.todokanai.composepracticenew.datasource.map
import com.todokanai.composepracticenew.datasource.reserveFileResolving
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.model.onSuccess
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import java.io.OutputStream

class FtpDownloader internal constructor(
    private val session: FtpCommandSession,
    private val treeCollector: FtpTreeCollector,
    private val dataCommands: DataCommandRunner,
    private val leftovers: LeftoverDiscarder,
    private val throttle: TransferThrottle,
    private val ioDispatcher: CoroutineDispatcher
) {

    internal suspend fun download(
        sources: List<DownloadSource>,
        resolveConflict: WriteConflictResolver,
        onProgress: ProgressListener
    ): IoResult<Unit> =
        finishingOnIo(ioDispatcher) {
            val preparation = PreparationProgressReporter(onProgress)
            val plans = sources.map { source -> source to planOf(source, preparation).also { if (it is IoResult.ConnectionLost) return@finishingOnIo it } }
            val sizes = plans.flatMap { (_, plan) -> (plan as? IoResult.Success)?.value?.fileSizes.orEmpty() }
            val progress = ByteProgressTracker(transferTotalOf(sizes), sizes.size, onProgress)
            forEachCollectingFailures(plans, nameOf = { (source, _) -> File(source.localPath).name }) { (_, plan) ->
                when (val planned = plan.valueOr { return@forEachCollectingFailures it }) {
                    is DownloadPlan.SingleFile -> downloadFile(planned, resolveConflict, progress)
                    is DownloadPlan.Tree -> downloadDirectory(planned, resolveConflict, progress)
                }
            }.onSuccess { progress.reportComplete() }
        }

    private suspend fun planOf(source: DownloadSource, preparation: PreparationProgressReporter): IoResult<DownloadPlan> =
        if (source.isDirectory) {
            treeCollector.collectRemoteTree(source.remotePath, preparation).map { DownloadPlan.Tree(source.remotePath, File(source.localPath), it) }
        } else {
            preparation.onEntryFound(File(source.localPath).name)
            val ftpPath = source.remotePath.serverPath
            session.withConnectedClient { client -> IoResult.Success(DownloadPlan.SingleFile(ftpPath, File(source.localPath), remoteFileSize(client, ftpPath))) }
        }

    private suspend fun downloadFile(plan: DownloadPlan.SingleFile, resolveConflict: WriteConflictResolver, progress: ByteProgressTracker): IoResult<Unit> {
        val localFile = plan.localFile
        val claimed = when (val slot = claimLocalFile(localFile, resolveConflict).valueOr { return it }) {
            is WriteSlot.Ready -> slot.value
            WriteSlot.Skipped -> return IoResult.Done.also { progress.passOverFile(localFile.name, plan.size) }
            WriteSlot.Link -> return IoResult.ItemFailed(FailureReason.UnsupportedLink()).also { progress.passOverFile(localFile.name, plan.size) }
        }
        progress.startFile()
        return receivingInto(claimed) { openOutput ->
            session.withConnectedClient { client ->
                downloadOne(
                    client, plan.ftpPath, localFile, openOutput,
                    onChunk = { bytesRead -> progress.addBytes(bytesRead.toLong(), localFile.name, plan.size) },
                    onAcked = { progress.onFileCompleted(localFile.name, plan.size) }
                )
            }
        }
    }

    private suspend fun downloadDirectory(plan: DownloadPlan.Tree, resolveConflict: WriteConflictResolver, progress: ByteProgressTracker): IoResult<Unit> {
        val remotePath = plan.remotePath
        val localRoot = plan.localRoot
        val slot = claimLocalDirectory(localRoot, resolveConflict).valueOr { failure ->
            progress.passOverItems(plan.items)
            return failure
        }
        when (slot) {
            is WriteSlot.Ready -> Unit
            WriteSlot.Skipped, WriteSlot.Link -> {
                progress.passOverItems(plan.items)
                return if (slot == WriteSlot.Link) IoResult.ItemFailed(FailureReason.UnsupportedLink()) else IoResult.Done
            }
        }
        val skippedDirs = mutableListOf<File>()
        return forEachCollectingFailures(
            plan.items,
            nameOf = { it.failurePath(remotePath) },
            isBlockedBy = { item, failed -> failed.isDirectoryEntry && failed.occupiedPath.isAncestorOf(item.occupiedPath) },
            onBlocked = { progress.passOverItem(it) }
        ) { item ->
            val localTarget = File(localRoot, item.locationPath.relativeTo(remotePath))
            val entry = when (item) {
                is ListedItem.Entry -> item.entry
                is ListedItem.Unreadable -> return@forEachCollectingFailures if (skippedDirs.any { localTarget.startsWith(it) }) IoResult.Done
                    else IoResult.ItemFailed(item.failureReason)
            }
            when {
                skippedDirs.any { localTarget.startsWith(it) } -> IoResult.Done.also { progress.passOverItem(item) }
                entry.isDirectory -> when (claimLocalDirectory(localTarget, resolveConflict).valueOr { return@forEachCollectingFailures it }) {
                    is WriteSlot.Ready -> IoResult.Done
                    WriteSlot.Skipped -> IoResult.Done.also { skippedDirs += localTarget }
                    WriteSlot.Link -> IoResult.ItemFailed(FailureReason.UnsupportedLink())
                }
                else -> {
                    val claimed = when (val slot = claimLocalFile(localTarget, resolveConflict).valueOr { return@forEachCollectingFailures it }) {
                        is WriteSlot.Ready -> slot.value
                        WriteSlot.Skipped -> return@forEachCollectingFailures IoResult.Done.also { progress.passOverFile(entry.name, entry.size) }
                        WriteSlot.Link -> return@forEachCollectingFailures IoResult.ItemFailed(FailureReason.UnsupportedLink()).also { progress.passOverFile(entry.name, entry.size) }
                    }
                    progress.startFile()
                    val entryFtpPath = item.locationPath.serverPath
                    receivingInto(claimed) { openOutput ->
                        session.withConnectedClient { client ->
                            downloadOne(
                                client, entryFtpPath, localTarget, openOutput,
                                onChunk = { bytesRead -> progress.addBytes(bytesRead.toLong(), entry.name, entry.size) },
                                onAcked = { progress.onFileCompleted(entry.name, entry.size) }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun ByteProgressTracker.passOverItems(items: List<ListedItem>) = items.forEach { passOverItem(it) }

    private fun ByteProgressTracker.passOverItem(item: ListedItem) {
        if (item is ListedItem.Entry && !item.isDirectoryEntry) passOverFile(item.entry.name, item.entry.size)
    }

    private suspend fun claimLocalDirectory(dir: File, resolveConflict: WriteConflictResolver): IoResult<WriteSlot<Unit>> =
        localIo {
            createParentOf(dir)
            IoResult.Success(createDirectoryResolving(dir) { resolveConflict.resolve(it) })
        }

    private suspend fun claimLocalFile(file: File, resolveConflict: WriteConflictResolver): IoResult<WriteSlot<ClaimedFile>> =
        localIo {
            createParentOf(file)
            IoResult.Success(
                reserveFileResolving(file) { resolveConflict.resolve(it) }.map { ClaimedFile(file, createdHere = it == FileReservation.CREATED) }
            )
        }

    private fun createParentOf(file: File) {
        file.parentFile?.takeUnless { it.isDirectory }?.let(::createDirectories)
    }

    private suspend fun receivingInto(claimed: ClaimedFile, receive: suspend (openOutput: () -> OutputStream) -> IoResult<Unit>): IoResult<Unit> {
        var opened = false
        val result = try {
            receive {
                opened = true
                atLocalEnd { LocalEndOutputStream(claimed.file.outputStream()) }
            }
        } catch (e: Throwable) {
            if (claimed.createdHere && !opened) leftovers.discardReporting(claimed.file)
            throw e
        }
        if (!claimed.createdHere || opened) return result
        return when (result) {
            is IoResult.Failure -> leftovers.discardInto(claimed.file, result)
            is IoResult.Success -> result.also { leftovers.discardReporting(claimed.file) }
        }
    }

    private class ClaimedFile(val file: File, val createdHere: Boolean)

    private sealed interface DownloadPlan {
        val fileSizes: List<Long?>

        class SingleFile(val ftpPath: String, val localFile: File, val size: Long?) : DownloadPlan {
            override val fileSizes: List<Long?> get() = listOf(size)
        }

        class Tree(val remotePath: FtpUri, val localRoot: File, val items: List<ListedItem>) : DownloadPlan {
            override val fileSizes: List<Long?> get() = fileEntries.map { it.size }

            val fileEntries: List<FileEntry> get() = items.mapNotNull { (it as? ListedItem.Entry)?.entry?.takeUnless { entry -> entry.isDirectory } }
        }
    }

    private suspend fun downloadOne(
        client: FtpCommandClient,
        ftpPath: String,
        localFile: File,
        openOutput: () -> OutputStream,
        onChunk: (Int) -> Unit,
        onAcked: suspend () -> Unit
    ): IoResult<Unit> {
        val outcome = dataCommands.run(
            client,
            DataStreamRequest.Retrieve(ftpPath),
            onCancel = { leftovers.discardReporting(localFile) }
        ) { stream ->
            openOutput().use { output -> pump(stream, output, throttle, onChunk) }
        }
        return transferResult(client, outcome, onAcked)
    }

    private fun remoteFileSize(client: FtpCommandClient, ftpPath: String): Long? {
        val replyCode = client.sendMlst(ftpPath)
        return FtpReplyRules.mlstEntrySize(replyCode, client.getReplyStrings())
    }

    private fun transferTotalOf(fileSizes: List<Long?>): TransferTotal {
        val knownSizes = fileSizes.filterNotNull()
        return TransferTotal.of(knownSizes.sum(), fileSizes.size - knownSizes.size)
    }
}

internal class DownloadSource(val remotePath: FtpUri, val localPath: String, val isDirectory: Boolean) {
    init {
        require(File(localPath).isAbsolute) { "로컬 경로는 절대 경로여야 한다: $localPath" }
    }
}
