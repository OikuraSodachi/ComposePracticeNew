package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

/** 같은 이름 판정도 잠금 안에서 한다 — 뒤의 추가가 앞의 쓰기의 결과로 묻도록. 기존 항목 지우기(zip4j가 사본 전체를 다시 쓴다)는 진행을 보고하지 않아, 그동안 진행 표시가 멈추고 취소는 지우기가 끝난 뒤 듣는다. */
@Singleton
class ZipArchiveAppend @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) {

    suspend fun addFiles(
        sources: Set<String>,
        archivePath: String,
        folderNames: List<String>,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        // 압축 해제와 같은 이유로 작업의 Job을 부모로 답을 기다린다 — 작업 취소가 기다림을 끝낸다
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        localIo {
            val archive = File(archivePath)
            if (!rewrite.canModify(archivePath)) return@localIo IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
            rewrite.withLock(archive) { locked -> addLocked(locked, sources, folderNames, ask, askPassword, job, onProgress) }
        }
    }

    private fun addLocked(
        locked: LockedZipArchive,
        sources: Set<String>,
        folderNames: List<String>,
        ask: (WriteConflict) -> ConflictChoice,
        askPassword: ArchivePasswordProvider,
        job: Job,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> {
        val archive = locked.file
        val collected = collectArchiveSources(sources)
        if (containsArchive(collected.entries, archive)) return IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself(archive.name))
        if (collected.entries.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress) else IoResult.PartiallyFailed(collected.skipped)
        }
        val checking = IndeterminateProgressReporter(onProgress)
        val passwords = askingPasswordSession(archive.name, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archive.name) } }
        val (plan, password) = rewrite.openOriginal(locked).use { original ->
            // 비밀번호는 쓰기 전에 기존 항목으로 확인한다 — 항목마다 다른 비밀번호는 지원 범위 밖이라, 틀린 비밀번호로 새 항목을 암호화하지 않도록
            val verified = zipPasswordCheckEntryOf(original.fileHeaders)?.let { entry ->
                passwords.verifiedPassword { candidate -> checkZipPassword(original, entry, candidate, passwords.reportChecking) }
            }
            appendPlanOf(collected.entries, original.fileHeaders, folderNames, archive.name, ask) to verified
        }
        if (plan.writes.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
        }
        writeAndReplace(locked, plan, password, onProgress).valueOr { return it }
        return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
    }

    /**
     * 같은 파일인지는 파일 시스템이 정한다(경로 표기가 달라도, 상위 폴더가 링크여도 가린다).
     */
    private fun containsArchive(entries: List<ArchiveSource>, archive: File): Boolean {
        if (!archive.exists()) return false
        val size = archive.length()
        return entries.any { it is ArchiveSource.Regular && it.bytes == size && Files.isSameFile(it.file.toPath(), archive.toPath()) }
    }

    private fun writeAndReplace(archive: LockedZipArchive, plan: AppendPlan, password: String?, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
        val files = plan.writes.mapNotNull { it.source as? ArchiveSource.Regular }
        // 사본 하나에 기존 항목을 지우면 zip4j가 사본을 한 번 더 다시 쓴다
        val copies = if (plan.replacedFileHeaderNames.isEmpty()) 1 else 2
        return rewrite.rewrite(archive, copies, files.sumOf { it.bytes }, files.size, password, onProgress) { zf, tracker ->
            if (plan.replacedFileHeaderNames.isNotEmpty()) unwrappingZipTask { zf.removeFiles(plan.replacedFileHeaderNames) }
            plan.writes.forEach { write(zf, it, password != null, tracker) }
        }
    }

    private fun write(zf: ZipFile, write: PlannedWrite, encrypt: Boolean, tracker: ByteProgressTracker) {
        when (val source = write.source) {
            is ArchiveSource.Folder -> unwrappingZipTask {
                zf.addStream(InputStream.nullInputStream(), ZipParameters().apply { fileNameInZip = "${write.target}/" })
            }
            is ArchiveSource.Regular -> {
                tracker.startFile()
                ReportingInputStream(source.file.inputStream(), tracker, source.file.name, source.bytes).use { input ->
                    unwrappingZipTask { zf.addStream(input, fileParameters(write.target, encrypt)) }
                }
                tracker.onFileCompleted(source.file.name, source.bytes)
            }
        }
    }

    private fun fileParameters(name: String, encrypt: Boolean): ZipParameters = ZipParameters().apply {
        fileNameInZip = name
        if (encrypt) {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
    }

    /**
     * zip4j가 내용을 끌어 읽는 동안 진행을 보고하고 취소를 확인하려고 쓴다.
     */
    private class ReportingInputStream(
        input: InputStream,
        private val tracker: ByteProgressTracker,
        private val fileName: String,
        private val fileBytes: Long,
    ) : FilterInputStream(input) {

        override fun read(): Int = super.read().also { if (it != -1) tracker.addBytes(1, fileName, fileBytes) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) tracker.addBytes(it.toLong(), fileName, fileBytes) }
    }
}
