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

/**
 * 기존 ZIP 압축 파일을 바꾸는 쓰기(추가·이름 변경)가 함께 쓰는 고쳐 쓰기 절차. 지원: 분할되지 않은 ZIP. 다른 형식과 분할 ZIP은 거부한다.
 * 원본은 건드리지 않는다: 같은 폴더의 임시 사본을 고치고, 사본을 장치에 기록한 뒤 원본 자리로 한 번에 교체한다([replaceFileAtomically]) —
 * 실패·취소하면 임시 사본만 지워 원본이 그대로 남고, 교체 도중 전원이 끊겨도 원본이나 다 쓴 사본 중 하나가 남는다.
 * 같은 압축 파일을 바꾸는 앱의 쓰기는 [withLock]으로 차례로 실행한다 — 뒤에 교체한 사본이 앞의 쓰기를 지우지 않는다.
 * 사본을 만든 뒤 교체하기 전에 다른 앱이 원본을 바꾸면 그 변경은 교체로 사라진다(지원 범위 밖 — 파일 시스템에 잠금이 없다).
 * @param freeSpaceOf 폴더가 놓인 파티션의 여유 공간을 구하는 함수. 테스트에서 공간 부족을 재현하도록 넘긴다
 * @param syncToDisk 다 쓴 사본을 교체 전에 장치에 기록하는 함수. 테스트에서 넘긴다
 * @param leftovers 끝까지 쓰지 못한 임시 사본을 지우고, 지우지 못하면 알리는 LeftoverDiscarder
 */
@Singleton
class ZipArchiveRewrite internal constructor(
    private val freeSpaceOf: (File) -> Long,
    private val syncToDisk: (File) -> Unit,
    private val leftovers: LeftoverDiscarder,
) {

    /** 실제 파일 시스템을 쓰는 고쳐 쓰기 부품을 만든다. Hilt가 사용하는 생성자다. */
    @Inject constructor(leftovers: LeftoverDiscarder) : this(File::getFreeSpace, ::forceToDisk, leftovers)

    /** 압축 파일의 정규 경로마다 쓰기를 차례로 실행하는 잠금 — 경로 표기가 달라도 같은 파일이면 같은 잠금이 되도록 정규 경로를 키로 쓴다. */
    private val archiveLocks = KeyedMutex<String>()

    /**
     * [archivePath]가 바꿀 수 있는 ZIP 이름인지 판정한다: 단일 `.zip`(대소문자 무관). 번호 분할(`.zip.001`)·PKWARE 분할의 다른 볼륨(`.z01`)은 아니다.
     * PKWARE 분할의 내용 목록 파일은 이름이 단일 ZIP과 같아 여기서 가리지 못하고 [openOriginal]이 열 때 거부한다.
     * @param archivePath 압축 파일 경로
     * @return 바꿀 수 있는 이름이면 true
     */
    fun canModify(archivePath: String): Boolean =
        (zipNameRoleOf(File(archivePath).name) as? ArchiveNameRole.Entry)?.set?.layout == VolumeLayout.SELF_LOCATING

    /**
     * [archive]를 바꾸는 쓰기를 잠금을 쥔 채 실행한다. 원본을 읽는 데서부터 교체까지를 [block] 안에서 한다 — 겹치면 뒤에 교체한 사본이 앞의 쓰기를 지운다.
     * 기다리는 동안 취소하면 기다림을 끝낸다.
     * @param archive 바꿀 압축 파일
     * @param block 잠금을 쥔 채 실행할 쓰기
     * @return [block]의 결과
     */
    suspend fun <T> withLock(archive: File, block: suspend () -> T): T = archiveLocks.withLock(archive.canonicalPath, block)

    /**
     * 원본 ZIP을 읽기용으로 연다. zip4j는 없는 파일과 0바이트 파일을 새로 만들 빈 아카이브로 여므로 먼저 확인한다. 분할 ZIP은 거부한다.
     * @param archive 원본 ZIP
     * @return 이름을 UTF-8로 읽도록 연 ZipFile
     * @throws NoSuchFileException [archive]가 없을 때
     * @throws LocalFailureException 파일이 아니거나 0바이트일 때([FailureReason.UnreadableArchive]), 분할 ZIP일 때([FailureReason.ArchiveNotModifiable])
     */
    fun openOriginal(archive: File): ZipFile {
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

    /**
     * 같은 폴더의 임시 사본을 [edit]로 고치고, 장치에 기록한 뒤 [archive] 자리로 교체한다. 끝까지 쓰지 못하면(취소·입출력 실패) 사본만 지운다.
     * 사본을 만드는 것도 파일 하나로 세어 진행을 보고한다 — 큰 압축 파일을 복사하는 동안에도 진행이 보이고 취소가 듣도록.
     * 완료 보고(취소를 확인한다)는 교체 전에 한다 — 교체한 뒤의 취소가 바뀐 압축 파일을 취소된 작업으로 알리지 않도록.
     * @param archive 원본 ZIP. [withLock]으로 잠근 채 부른다
     * @param copies 고치는 동안 필요한 압축 파일 크기의 배수(사본 하나, zip4j가 사본을 다시 쓰는 작업마다 하나 더)
     * @param addedBytes [edit]가 사본에 더 넣을 바이트 수
     * @param addedFiles [edit]가 진행을 보고하며 넣을 파일 수
     * @param password 사본을 열 비밀번호. 새 항목을 암호화할 때만 넘긴다
     * @param onProgress 진행 상태를 수신하는 콜백
     * @param edit 연 사본을 고치는 함수. 넣는 파일의 진행은 받은 보고기에 보고한다
     * @return 결과. 공간이 부족하면 아무것도 쓰지 않고 실패한다
     */
    fun rewrite(
        archive: File,
        copies: Int,
        addedBytes: Long,
        addedFiles: Int,
        password: String?,
        onProgress: (ProgressPhase) -> Unit,
        edit: (ZipFile, ByteProgressTracker) -> Unit,
    ): IoResult<Unit> {
        val dir = archive.absoluteFile.parentFile
        checkDiskSpace(archive.length() * copies + addedBytes, freeSpaceOf(dir))?.let { return IoResult.ItemFailed(it) }
        val tracker = ByteProgressTracker(archive.length() + addedBytes, addedFiles + 1, onProgress)
        tracker.reportStart()
        val copy = File.createTempFile(".${archive.name}.", ".tmp", dir)
        return leftovers.deletingUnlessCompleted(copy) {
            copyWithProgress(archive, copy, tracker)
            ZipFile(copy, password?.toCharArray()).use { zf ->
                zf.charset = Charsets.UTF_8
                edit(zf, tracker)
            }
            syncToDisk(copy)
            tracker.reportComplete()
            replaceFileAtomically(copy, archive)
        }
    }

    /**
     * [archive]를 [copy]에 진행을 보고하며 복사한다.
     * @param archive 원본
     * @param copy 이 작업이 만든 빈 임시 파일
     * @param tracker 누적 진행률 보고기
     */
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
