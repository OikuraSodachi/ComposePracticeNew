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

/**
 * 로컬 파일·폴더를 기존 ZIP 압축 파일 안의 폴더에 넣는다. 지원 형식과 원본을 사본으로 교체하는 방식은 [ZipArchiveRewrite]를 따른다.
 * 같은 이름의 항목은 쓰기 전에 모두 묻고(어떻게 할지는 [appendPlanOf]가 정한다), 덮어쓸 기존 항목은 사본에서 한 번에 지운 뒤 새 항목을 넣는다.
 * 같은 압축 파일을 바꾸는 앱의 쓰기는 차례로 실행한다. 기다리는 동안 진행 표시는 시작 상태에 머물고, 취소하면 기다림을 끝낸다.
 * 같은 이름 판정도 잠금 안에서 해, 뒤의 추가는 앞의 쓰기의 결과로 묻는다. 모두 건너뛰면 압축 파일을 다시 쓰지 않는다.
 * 압축 파일에 암호화된 항목이 없으면 비밀번호를 묻지 않고 새 항목도 암호화하지 않는다. 공간 검사는 원본 크기(덮어쓰면 두 배) + 넣을 크기다.
 * 기존 항목 지우기(zip4j가 사본 전체를 다시 쓴다)는 진행을 보고하지 않아, 그동안 진행 표시가 멈추고 취소는 지우기가 끝난 뒤 듣는다.
 * @param rewrite 압축 파일을 잠그고 사본으로 고쳐 교체하는 ZipArchiveRewrite
 */
@Singleton
class ZipArchiveAppend @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) {

    /**
     * [sources]를 [archivePath] 안의 [folderNames] 폴더에 넣는다. 규칙은 [com.todokanai.composepracticenew.repository.ArchiveAddRepository.addFiles]와 같다.
     * @param sources 넣을 로컬 파일·폴더 경로
     * @param archivePath 항목을 넣을 ZIP 경로
     * @param folderNames 압축 파일 루트부터 넣을 폴더까지의 폴더 이름들
     * @param resolveConflict 같은 이름의 항목을 만났을 때 처리 방법을 묻는 통로
     * @param askPassword 암호화된 압축 파일의 비밀번호를 묻는 통로
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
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
            // 충돌 판정도 잠금 안에서 해, 뒤의 추가가 앞의 쓰기가 넣은 항목과의 겹침을 묻는다
            rewrite.withLock(archive) { addLocked(archive, sources, folderNames, ask, askPassword, job, onProgress) }
        }
    }

    /**
     * [archive]의 잠금을 쥔 채 [sources]를 [folderNames] 폴더에 넣는다.
     * @param archive 항목을 넣을 ZIP
     * @param sources 넣을 로컬 파일·폴더 경로
     * @param folderNames 압축 파일 루트부터 넣을 폴더까지의 폴더 이름들
     * @param ask 겹침의 처리 방법을 묻는 함수
     * @param askPassword 암호화된 압축 파일의 비밀번호를 묻는 통로
     * @param job 비밀번호 답을 기다리는 동안 부모로 삼을 작업의 Job
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
    private fun addLocked(
        archive: File,
        sources: Set<String>,
        folderNames: List<String>,
        ask: (WriteConflict) -> ConflictChoice,
        askPassword: ArchivePasswordProvider,
        job: Job,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> {
        val collected = collectArchiveSources(sources)
        if (containsArchive(collected.entries, archive)) return IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself(archive.name))
        if (collected.entries.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress) else IoResult.PartiallyFailed(collected.skipped)
        }
        val checking = IndeterminateProgressReporter(onProgress)
        val passwords = askingPasswordSession(archive.name, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archive.name) } }
        val (plan, password) = rewrite.openOriginal(archive).use { original ->
            // 비밀번호는 쓰기 전에 기존 항목으로 확인한다 — 항목마다 다른 비밀번호는 지원 범위 밖이라, 틀린 비밀번호로 새 항목을 암호화하지 않도록
            val verified = zipPasswordCheckEntryOf(original.fileHeaders)?.let { entry ->
                passwords.verifiedPassword { candidate -> checkZipPassword(original, entry, candidate, passwords.reportChecking) }
            }
            appendPlanOf(collected.entries, original.fileHeaders, folderNames, archive.name, ask) to verified
        }
        if (plan.writes.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
        }
        writeAndReplace(archive, plan, password, onProgress).valueOr { return it }
        return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
    }

    /**
     * 넣을 항목에 [archive] 자신이 있는지 판정한다. 같은 파일인지는 파일 시스템이 정한다(경로 표기가 달라도, 상위 폴더가 링크여도 가린다).
     * @param entries 넣을 항목
     * @param archive 항목을 넣을 압축 파일
     * @return [archive] 자신이 있으면 true
     */
    private fun containsArchive(entries: List<ArchiveSource>, archive: File): Boolean {
        if (!archive.exists()) return false
        val size = archive.length()
        return entries.any { it is ArchiveSource.Regular && it.bytes == size && Files.isSameFile(it.file.toPath(), archive.toPath()) }
    }

    /**
     * [plan]대로 사본에 쓰고 [archive] 자리로 교체한다([ZipArchiveRewrite.rewrite]).
     * @param archive 원본 ZIP
     * @param plan 쓸 항목과 지울 기존 항목
     * @param password 새 파일 항목을 AES-256으로 암호화할 비밀번호. null이면 암호화하지 않는다
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과. 공간이 부족하면 아무것도 쓰지 않고 실패한다
     */
    private fun writeAndReplace(archive: File, plan: AppendPlan, password: String?, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
        val files = plan.writes.mapNotNull { it.source as? ArchiveSource.Regular }
        // 사본 하나에 기존 항목을 지우면 zip4j가 사본을 한 번 더 다시 쓴다
        val copies = if (plan.removals.isEmpty()) 1 else 2
        return rewrite.rewrite(archive, copies, files.sumOf { it.bytes }, files.size, password, onProgress) { zf, tracker ->
            if (plan.removals.isNotEmpty()) unwrappingZipTask { zf.removeFiles(plan.removals) }
            plan.writes.forEach { write(zf, it, password != null, tracker) }
        }
    }

    /**
     * 정한 항목 하나를 [zf]에 넣는다. 폴더는 내용 없는 `이름/` 항목으로, 파일은 내용을 읽으며 진행을 보고한다.
     * @param zf 쓰는 중인 사본
     * @param write 넣을 항목
     * @param encrypt 파일 항목을 AES-256으로 암호화하는지
     * @param tracker 누적 진행률 보고기
     */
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

    /**
     * 파일 항목의 쓰기 설정을 만든다. 압축([ZipArchiveCompressor])과 같은 암호화를 쓴다.
     * @param name 압축 파일 안의 '/' 구분 경로
     * @param encrypt AES-256으로 암호화하는지
     * @return 항목 이름과 암호화 설정을 담은 ZipParameters
     */
    private fun fileParameters(name: String, encrypt: Boolean): ZipParameters = ZipParameters().apply {
        fileNameInZip = name
        if (encrypt) {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
    }

    /**
     * 읽은 바이트마다 [tracker]에 진행을 보고하는 입력. zip4j가 내용을 끌어 읽는 동안 진행을 보고하고 취소를 확인하려고 쓴다.
     * @param input 원본 입력
     * @param tracker 누적 진행률 보고기
     * @param fileName 보고에 보일 파일 이름
     * @param fileBytes 파일의 전체 크기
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
