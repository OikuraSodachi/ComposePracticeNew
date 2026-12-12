package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalEntryKind
import com.todokanai.composepracticenew.datasource.LocalTreeEntry
import com.todokanai.composepracticenew.datasource.entryKind
import com.todokanai.composepracticenew.datasource.localIo
import com.todokanai.composepracticenew.datasource.localTreeTopDown
import com.todokanai.composepracticenew.datasource.slashRelativePathOf
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.LeftoverCause
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.onSuccess
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 전송의 한쪽 끝이 로컬 파일이므로 로컬 스트림 개폐는 이 클래스가 담당한다. 세션 경계 안의 로컬 파일 I/O는 [DataCommandRunner]의 exchange에서만 한다 — 경계는 던져진 IOException을 세션 종료로 보기 때문이다. */
class FtpUploader internal constructor(
    private val session: FtpCommandSession,
    private val cmd: FtpCommandExecutor,
    private val dataCommands: DataCommandRunner,
    private val notices: OperationNoticeReporter
) {

    internal suspend fun upload(sources: List<UploadSource>, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit> =
        withContext(Dispatchers.IO) {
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
            override val files: List<File> get() = entries.filter { uploadActionOf(it.kind) == UploadAction.UploadFile && it.file.isFile }.map { it.file }
        }
    }

    /**
     * 파일 순번은 열기 전에 올린다 — 열지 못한 파일도 한 파일로 세어 다음 파일의 순번이 밀리지 않도록.
     */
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
        // 디렉터리 자신의 실패는 빈 경로로 둔다 — 바깥 묶음이 항목 이름 아래로 옮긴다
        return forEachCollectingFailures(plan.entries, nameOf = { localDir.slashRelativePathOf(it.file) }) { treeEntry ->
            val entry = treeEntry.file
            val relativePath = localDir.slashRelativePathOf(entry)
            val entryFtpPath = if (relativePath.isEmpty()) ftpPath else "$ftpPath/$relativePath"
            when (val action = uploadActionOf(treeEntry.kind)) {
                is UploadAction.Skip -> IoResult.ItemFailed(action.reason)
                UploadAction.CreateDirectory -> cmd.ensureDirectory(entryFtpPath)
                UploadAction.UploadFile -> uploadFile(entry, entryFtpPath, progress)
            }
        }
    }

    /**
     * 열 수 없는 파일은 STOR를 보내기 전에 이 항목의 실패로 끝내, 같은 이름의 서버 파일을 건드리지 않는다([uploadOne]). 세션 경계 밖이므로 이 실패는 세션과 무관하다.
     */
    private suspend fun uploadingFrom(localFile: File, upload: suspend (InputStream) -> IoResult<Unit>): IoResult<Unit> {
        val input = localIo(describe = { FailureReason.TransferFailed(it.message) }) { IoResult.Success(localFile.inputStream()) }.valueOr { return it }
        return try {
            upload(input)
        } finally {
            // 읽기만 한 스트림이라 닫기 실패는 전송 결과와 무관하다
            runCatching { input.close() }
        }
    }

    /** 취소가 아닌 실패로 멈추면 남은 파일을 지우지 않는다 — 실패는 결과로 알리며 남은 파일의 정리는 지원 범위 밖이다(#428). */
    private suspend fun uploadOne(
        client: FtpCommandClient,
        ftpPath: String,
        input: InputStream,
        onChunk: (Int) -> Unit,
        onAcked: suspend () -> Unit
    ): IoResult<Unit> {
        // (그대로) STOR는 같은 이름의 파일을 덮어쓴다. 알려진 한계: 서버가 목록에서 숨긴 같은 이름의 파일은 충돌 검사에 보이지 않아 묻지 않고 덮어쓴다([FtpListingReader.identifiedListing])
        val outcome = try {
            dataCommands.run(client, DataStreamRequest.Store(ftpPath)) { stream -> pump(input, stream, onChunk) }
        } catch (e: CancellationException) {
            discardCancelledUpload(client, ftpPath)
            throw e
        }
        return transferResult(client, outcome, onAcked)
    }

    /**
     * 취소로 멈춘 업로드가 서버에 남겼을 수 있는 받다 만 파일을 DELE로 지운다. 중단된 STOR의 파일을 남길지는 서버마다 다르므로(RFC 959에 정함 없음) 지우기를 시도한다.
     * 지우지 못하면 남았을 수 있다고 이유(서버의 거부 응답, 세션 종료)와 함께 알린다.
     * 취소는 결과로 돌려줄 수 없으므로 작업 메시지 알림함에 직접 넣는다.
     * @param client 잠금을 확보한 FTP 클라이언트
     * @param ftpPath 취소된 업로드의 원격 파일 FTP 경로
     */
    private suspend fun discardCancelledUpload(client: FtpCommandClient, ftpPath: String) {
        val cause = when (val cleanup = dataCommands.cleanUpAfterCancel(client) { client.deleteFile(ftpPath) }) {
            CancelCleanup.Done -> return
            is CancelCleanup.Refused -> LeftoverCause.Refused(cleanup.reply.trim())
            CancelCleanup.SessionEnded -> LeftoverCause.SessionEnded
        }
        notices.report(NoticeMessage.Leftover(ftpPath, cause))
    }
}

/**
 * [FtpUploader.upload]로 올릴 로컬 항목 하나와 저장할 원격 자리.
 * @param localPath 올릴 로컬 파일 또는 디렉터리의 절대 경로
 * @param remotePath 저장될 원격 파일 또는 디렉터리의 절대 경로
 */
internal class UploadSource(val localPath: String, val remotePath: FtpUri)
