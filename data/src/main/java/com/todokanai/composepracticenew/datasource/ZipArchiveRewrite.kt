package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import java.io.File
import java.io.IOException
import java.nio.file.NoSuchFileException
import javax.inject.Inject
import javax.inject.Singleton

/** [ZipArchiveRewrite.withLock]이 잠금을 쥔 블록에만 넘긴다 — 잠그지 않고 원본을 열거나 고치는 코드가 컴파일되지 않도록. */
sealed interface LockedZipArchive {
    val file: File
}

/** 사본을 장치에 기록한 뒤 원본 자리로 원자 교체한다([replaceFileAtomically]) — 교체 도중 전원이 끊겨도 원본이나 다 쓴 사본 중 하나가 남도록. 사본을 만든 뒤 교체하기 전에 다른 앱이 원본을 바꾸면 그 변경은 교체로 사라진다(지원 범위 밖 — 파일 시스템에 잠금이 없다). [freeSpaceOf]·[syncToDisk]는 테스트가 공간 부족과 기록 실패를 재현하도록 받는다. */
@Singleton
class ZipArchiveRewrite internal constructor(
    private val freeSpaceOf: (File) -> Long,
    private val syncToDisk: (File) -> Unit,
    private val leftovers: LeftoverDiscarder,
) {

    @Inject constructor(leftovers: LeftoverDiscarder) : this(File::getFreeSpace, ::forceToDisk, leftovers)

    /** 압축 파일의 정규 경로마다 쓰기를 차례로 실행하는 잠금 — 경로 표기가 달라도 같은 파일이면 같은 잠금이 되도록 정규 경로를 키로 쓴다. */
    private val archiveLocks = KeyedMutex<String>()

    /** PKWARE 분할의 내용 목록 파일은 이름이 단일 ZIP과 같아 여기서 가리지 못하고 [openOriginal]이 열 때 거부한다. */
    fun canModify(archivePath: String): Boolean =
        (zipNameRoleOf(File(archivePath).name) as? ArchiveNameRole.Entry)?.set?.layout == VolumeLayout.SELF_LOCATING

    /** 원본을 읽는 데서부터 교체까지를 [block] 안에서 한다 — 겹치면 뒤에 교체한 사본이 앞의 쓰기를 지운다. */
    suspend fun <T> withLock(archive: File, block: suspend (LockedZipArchive) -> T): T = archiveLocks.withLock(archive.canonicalPath) { block(Held(archive)) }

    /** zip4j는 없는 파일과 0바이트 파일을 새로 만들 빈 아카이브로 여므로 먼저 확인한다. */
    fun openOriginal(locked: LockedZipArchive): ZipFile {
        val archive = locked.file
        if (!archive.exists()) throw NoSuchFileException(archive.path)
        if (!archive.isFile || archive.length() == 0L) throw LocalFailureException(FailureReason.UnreadableArchive(archive.name))
        val zf = ZipFile(archive).apply { charset = Charsets.UTF_8 }
        val split = try {
            zf.isSplitArchive
        } catch (e: IOException) {
            zf.close()
            throw e
        }
        if (split) {
            zf.close()
            throw LocalFailureException(FailureReason.ArchiveNotModifiable(archive.name))
        }
        return zf
    }

    /** 사본을 만드는 것도 파일 하나로 세어 진행을 보고한다 — 큰 압축 파일을 복사하는 동안에도 진행이 보이고 취소가 듣도록. 완료 보고(취소를 확인한다)는 교체 전에 한다 — 교체한 뒤의 취소가 바뀐 압축 파일을 취소된 작업으로 알리지 않도록. [archiveSizeMultiple]은 사본 하나에, zip4j가 사본을 다시 쓰는 작업마다 하나를 더한다. */
    fun rewrite(
        locked: LockedZipArchive,
        archiveSizeMultiple: Int,
        addedBytes: Long,
        addedFiles: Int,
        newEntryPassword: String?,
        onProgress: (ProgressPhase) -> Unit,
        edit: (ZipFile, ByteProgressTracker) -> Unit,
    ): IoResult<Unit> {
        val archive = locked.file
        val dir = archive.absoluteFile.parentFile
        checkDiskSpace(archive.length() * archiveSizeMultiple + addedBytes, freeSpaceOf(dir))?.let { return IoResult.ItemFailed(it) }
        val tracker = ByteProgressTracker(archive.length() + addedBytes, addedFiles + 1, onProgress)
        tracker.reportStart()
        val copy = File.createTempFile(".${archive.name}.", ".tmp", dir)
        return leftovers.deletingUnlessCompleted(copy) {
            copyWithProgress(archive, copy, tracker)
            ZipFile(copy, newEntryPassword?.toCharArray()).use { zf ->
                zf.charset = Charsets.UTF_8
                edit(zf, tracker)
            }
            syncToDisk(copy)
            tracker.reportComplete()
            replaceFileAtomically(copy, archive)
        }
    }

    private class Held(override val file: File) : LockedZipArchive

    private fun copyWithProgress(archive: File, copy: File, tracker: ByteProgressTracker) {
        val size = archive.length()
        tracker.startFile()
        archive.inputStream().use { input -> copy.outputStream().use { output -> tracker.pump(input, output, archive.name, size) } }
        tracker.onFileCompleted(archive.name, size)
    }
}

/**
 * zip4j 작업을 실행하고, zip4j가 감싼 예외를 원래 예외로 되돌린다 — zip4j는 작업 안에서 난 예외(진행 보고가 던진 취소, 구현 오류, 입출력 실패)를
 * 모두 [ZipException]으로 감싸, 그대로 두면 취소가 입출력 실패로 바뀐다.
 * @param block 실행할 zip4j 작업
 * @return [block]의 결과
 */
internal inline fun <T> unwrappingZipTask(block: () -> T): T =
    try {
        block()
    } catch (e: ZipException) {
        val cause = e.cause
        if (e.javaClass == ZipException::class.java && (cause is RuntimeException || cause is IOException)) throw cause
        throw e
    }
