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
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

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

    private fun containsArchive(entries: List<ArchiveSource>, archive: File): Boolean {
        if (!archive.exists()) return false
        val size = archive.length()
        return entries.any { it is ArchiveSource.Regular && it.bytes == size && Files.isSameFile(it.file.toPath(), archive.toPath()) }
    }

    private fun writeAndReplace(archive: LockedZipArchive, plan: AppendPlan, password: String?, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
        val files = plan.writes.mapNotNull { it.source as? ArchiveSource.Regular }
        val copies = if (plan.replacedFileHeaderNames.isEmpty()) 1 else 2
        return rewrite.rewrite(archive, copies, files.sumOf { it.bytes }, files.size, password, onProgress) { zf, tracker ->
            if (plan.replacedFileHeaderNames.isNotEmpty()) unwrappingZipTask { zf.removeFiles(plan.replacedFileHeaderNames) }
            plan.writes.forEach { write(zf, it, password != null, tracker) }
        }
    }

    private fun write(zf: ZipFile, write: PlannedWrite, encrypt: Boolean, tracker: ByteProgressTracker) {
        when (val source = write.source) {
            is ArchiveSource.Folder -> unwrappingZipTask {
                zf.addStream(ByteArrayInputStream(ByteArray(0)), ZipParameters().apply { fileNameInZip = "${write.target}/" })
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
