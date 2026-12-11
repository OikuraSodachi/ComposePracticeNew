package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.valueOr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class LocalArchiveCompression @Inject constructor(
    private val compressors: Map<ArchiveFormat, @JvmSuppressWildcards ArchiveCompressor>,
    private val leftovers: LeftoverDiscarder
) {

    fun supportedFormats(): Set<ArchiveFormat> = compressors.keys

    /**
     * [targetFiles]를 [parentPath] 아래 `[baseName][ArchiveFormat.extension]` 아카이브로 압축한다. 그 이름이 이미 있으면 덮어쓰지 않고 `이름 (n).확장자` 형태의 새 이름으로 만든다.
     * @param parentPath 아카이브를 만들 디렉터리 경로
     * @param baseName 만들 아카이브 이름(확장자 제외)
     * @param format 만들 아카이브 형식
     * @param password 파일 항목을 AES-256으로 암호화할 비밀번호(비어 있지 않다). null이면 암호화하지 않는다
     * @return 압축 결과. [format]을 쓰는 구현이 없으면 아무것도 만들지 않고 실패한다
     */
    suspend fun compress(
        targetFiles: Set<String>,
        parentPath: String,
        baseName: String,
        format: ArchiveFormat,
        password: String?,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        localIo {
            val compressor = compressors[format] ?: return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(format.extension))
            compressEntries(compressor, targetFiles, File(parentPath, "$baseName${format.extension}"), password, onProgress)
        }
    }

    private fun compressEntries(compressor: ArchiveCompressor, targetFiles: Set<String>, desired: File, password: String?, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
        val collected = collectArchiveSources(targetFiles)
        val entries = collected.entries
        val skipped = collected.skipped
        if (entries.isEmpty()) {
            return if (skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress)
                   else IoResult.PartiallyFailed(skipped)
        }
        val files = entries.filterIsInstance<ArchiveSource.Regular>()
        val totalBytes = files.sumOf { it.bytes }
        checkDiskSpace(totalBytes, (desired.parentFile ?: desired).freeSpace)
            ?.let { return IoResult.ItemFailed(it) }
        val tracker = ByteProgressTracker(totalBytes, files.size, onProgress)
        tracker.reportStart()
        // 압축 대상 목록을 만든 뒤에 새 파일을 확보 — 기존 파일(선택 항목 자신 포함)은 절대 열지 않으므로 잘라내기·자기 참조가 생기지 않는다
        val output = createUniqueFile(desired)
        // 끝까지 쓰지 못한 아카이브는 통째로 지운다 — 이 호출이 새로 만든 파일이라 기존 파일을 건드리지 않는다.
        // 입출력 실패도 지운다: zip4j는 닫을 때 목차를 써서, 멈춘 곳까지만 담은 아카이브가 다른 앱에서 정상으로 열린다(#427).
        // 완료 보고도 취소를 확인하므로 함께 감싼다 — 다 쓴 직후의 취소도 아카이브를 남기지 않아, 실패·취소된 압축은 파일이 없거나 지우지 못했다고 알린다
        leftovers.deletingUnlessCompleted(output) {
            compressor.write(entries, output, password, tracker)
            tracker.reportComplete()
        }.valueOr { return it }
        return if (skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(skipped)
    }

    /**
     * [desired] 경로에 새 파일을 만들어 반환한다. 이미 있으면 `이름 (1).확장자`, `이름 (2).확장자` … 순으로 비어 있는 이름을 찾는다.
     * 존재 확인과 생성을 [File.createNewFile] 한 번으로 처리해, 확인 직후 다른 곳에서 같은 이름이 생겨도 덮어쓰지 않는다.
     * @param desired 사용자가 지정한 생성 경로
     * @return 이 호출이 새로 만든 빈 파일
     */
    private fun createUniqueFile(desired: File): File =
        generateSequence(0) { it + 1 }
            .map { index -> numberedFile(desired, index) }
            .first { it.createNewFile() }

    private fun numberedFile(desired: File, index: Int): File {
        if (index == 0) return desired
        val baseNameEnd = FileNameParts.baseNameEnd(desired.name)
        return File(desired.parentFile, FileNameParts.numbered(desired.name.substring(0, baseNameEnd), desired.name.substring(baseNameEnd), index))
    }
}
