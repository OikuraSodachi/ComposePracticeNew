package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.datasource.FileReservation
import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.datasource.WriteSlot
import com.todokanai.composepracticenew.datasource.createDirectoryResolving
import com.todokanai.composepracticenew.datasource.localIo
import com.todokanai.composepracticenew.datasource.map
import com.todokanai.composepracticenew.datasource.reserveFileResolving
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.model.onSuccess
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 로컬 파일 자리 확보·개폐는 전송의 한쪽 끝이 로컬 파일이라 이 클래스가 맡는다. 세션 경계 안의 로컬 파일 I/O는 [DataCommandRunner]의 exchange에서만 한다 — 경계는 던져진 IOException을 세션 종료로 보기 때문이다. 덮어쓸 로컬 파일은 서버가 전송을 받아들인 뒤에 연다 — 거부되면 기존 파일을 비우지 않는다. */
class FtpDownloader internal constructor(
    private val session: FtpCommandSession,
    private val treeCollector: FtpTreeCollector,
    private val dataCommands: DataCommandRunner,
    private val leftovers: LeftoverDiscarder
) {

    /** 로컬 파일·폴더 자리는 세션 잠금 밖에서 먼저 확보하고 이미 있으면 [resolveConflict]에 묻는다 — 답을 기다리는 동안 세션을 붙잡지 않도록. */
    internal suspend fun download(
        sources: List<DownloadSource>,
        resolveConflict: WriteConflictResolver,
        onProgress: (ProgressPhase) -> Unit = {}
    ): IoResult<Unit> =
        withContext(Dispatchers.IO) {
            val preparation = PreparationProgressReporter(onProgress)
            val plans = sources.map { source -> source to planOf(source, preparation).also { if (it is IoResult.ConnectionLost) return@withContext it } }
            val sizes = plans.flatMap { (_, plan) -> (plan as? IoResult.Success)?.value?.fileSizes.orEmpty() }
            val progress = ByteProgressTracker(transferTotalOf(sizes), sizes.size, onProgress)
            forEachCollectingFailures(plans, nameOf = { (source, _) -> File(source.localPath).name }) { (_, plan) ->
                when (val planned = plan.valueOr { return@forEachCollectingFailures it }) {
                    is DownloadPlan.SingleFile -> downloadFile(planned, resolveConflict, progress)
                    is DownloadPlan.Tree -> downloadDirectory(planned, resolveConflict, progress)
                }
            }.onSuccess { progress.reportComplete() }
        }

    /**
     * 찾은 항목을 [preparation]에 알린다 — 수집이 오래 걸려도 진행이 보이고 취소가 듣도록(#284).
     */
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
        localFile.parentFile?.mkdirs()
        // 건너뛰면 받을 것이 없으므로 완료다. 자리에 링크가 있으면 받지 않고 실패한다
        val claimed = when (val slot = claimLocalFile(localFile, resolveConflict).valueOr { return it }) {
            is WriteSlot.Ready -> slot.value
            WriteSlot.Skipped -> return IoResult.Done.also { progress.passOver(localFile.name, plan.size) }
            WriteSlot.Link -> return IoResult.ItemFailed(FailureReason.UnsupportedLink()).also { progress.passOver(localFile.name, plan.size) }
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

    /** 알려진 한계: 서버가 목록에서 숨긴 항목([FtpListingReader.identifiedListing])은 받지 않으며, 누락을 알리지 않고 완료로 보고한다. */
    private suspend fun downloadDirectory(plan: DownloadPlan.Tree, resolveConflict: WriteConflictResolver, progress: ByteProgressTracker): IoResult<Unit> {
        val remotePath = plan.remotePath
        val localRoot = plan.localRoot
        localRoot.parentFile?.mkdirs()
        // 받을 폴더 자리에 같은 이름이 있어 건너뛰면 받을 것이 없으므로 완료다. 링크가 있으면 받지 않고 실패한다
        when (val slot = claimLocalDirectory(localRoot, resolveConflict).valueOr { return it }) {
            is WriteSlot.Ready -> Unit
            WriteSlot.Skipped, WriteSlot.Link -> {
                plan.fileEntries.forEach { progress.passOver(it.name, it.size) }
                return if (slot == WriteSlot.Link) IoResult.ItemFailed(FailureReason.UnsupportedLink()) else IoResult.Done
            }
        }
        // 건너뛰기로 했거나 링크가 있는 폴더. 그 아래 항목은 묻지 않고 건너뛴다 — 링크 아래에 만들면 링크가 가리키는 곳에 쓰므로
        val skippedDirs = mutableListOf<File>()
        return forEachCollectingFailures(plan.items, nameOf = { it.failureName(remotePath) }) { item ->
            val localTarget = File(localRoot, item.locationPath.relativeTo(remotePath))
            val entry = when (item) {
                is ListedItem.Entry -> item.entry
                // 건너뛰기로 한 폴더 안이면 받을 것이 아니었으므로 완료다
                is ListedItem.Unreadable -> return@forEachCollectingFailures if (skippedDirs.any { localTarget.startsWith(it) }) IoResult.Done
                    else IoResult.ItemFailed(item.failureReason)
            }
            when {
                skippedDirs.any { localTarget.startsWith(it) } -> IoResult.Done.also { if (!entry.isDirectory) progress.passOver(entry.name, entry.size) }
                entry.isDirectory -> when (claimLocalDirectory(localTarget, resolveConflict).valueOr { return@forEachCollectingFailures it }) {
                    is WriteSlot.Ready -> IoResult.Done
                    WriteSlot.Skipped -> IoResult.Done.also { skippedDirs += localTarget }
                    WriteSlot.Link -> IoResult.ItemFailed(FailureReason.UnsupportedLink()).also { skippedDirs += localTarget }
                }
                else -> {
                    localTarget.parentFile?.mkdirs()
                    val claimed = when (val slot = claimLocalFile(localTarget, resolveConflict).valueOr { return@forEachCollectingFailures it }) {
                        is WriteSlot.Ready -> slot.value
                        WriteSlot.Skipped -> return@forEachCollectingFailures IoResult.Done.also { progress.passOver(entry.name, entry.size) }
                        WriteSlot.Link -> return@forEachCollectingFailures IoResult.ItemFailed(FailureReason.UnsupportedLink()).also { progress.passOver(entry.name, entry.size) }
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

    private fun ByteProgressTracker.passOver(name: String, size: Long?) {
        skipFiles(1)
        size?.let { addBytes(it, name, fileBytes = null) }
    }

    private suspend fun claimLocalDirectory(dir: File, resolveConflict: WriteConflictResolver): IoResult<WriteSlot<Unit>> =
        localIo(describe = { FailureReason.TransferFailed(it.message) }) { IoResult.Success(createDirectoryResolving(dir) { resolveConflict.resolve(it) }) }

    private suspend fun claimLocalFile(file: File, resolveConflict: WriteConflictResolver): IoResult<WriteSlot<ClaimedFile>> =
        localIo(describe = { FailureReason.TransferFailed(it.message) }) {
            IoResult.Success(
                reserveFileResolving(file) { resolveConflict.resolve(it) }.map { ClaimedFile(file, createdHere = it == FileReservation.CREATED) }
            )
        }

    /** 이 다운로드가 만든 빈 파일은 받기 시작하지 못하고 끝나면 지운다 — 받지 않은 빈 파일이 받은 파일처럼 남지 않도록(#431). */
    private suspend fun receivingInto(claimed: ClaimedFile, receive: suspend (openOutput: () -> OutputStream) -> IoResult<Unit>): IoResult<Unit> {
        var opened = false
        val result = try {
            receive {
                opened = true
                claimed.file.outputStream()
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
            openOutput().use { output -> pump(stream, output, onChunk) }
        }
        return transferResult(client, outcome, onAcked)
    }

    /** 응답을 끝까지 읽은 뒤 항목 줄만 해석하므로, 응답을 읽다 실패한 예외(연결 끊김·타임아웃·응답 형식 오류)는 삼키지 않고 전파해 [FtpSession.withConnectedClient]가 세션을 종료하게 한다. FTPClient.mlistFile은 응답 읽기 실패와 항목 해석 실패를 같은 예외로 섞어 던지므로 쓰지 않는다. */
    private fun remoteFileSize(client: FtpCommandClient, ftpPath: String): Long? {
        val replyCode = client.sendMlst(ftpPath)
        return FtpReplyRules.mlstEntrySize(replyCode, client.getReplyStrings())
    }

    /**
     * 크기를 모르는 파일이 하나라도 있으면 전체 크기를 모른다 — 아는 크기만 더한 합계로 퍼센트를 내면 받는 바이트가 합계를 넘어 진행률이 거짓이 되므로, 아는 크기의 합은 따로 둔다. 0바이트 파일도 크기를 아는 파일이다.
     */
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
