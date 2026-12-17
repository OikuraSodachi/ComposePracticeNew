package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.SevenZipNativeInitializationException
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Date

/** 형식마다 이름 규칙과 받는 형식만 다르므로 형식별 인스턴스를 만든다([rar]·[sevenZip]·[iso]). 형식은 라이브러리의 자동 판별에 맡기지 않고 [formats]의 순서대로 지정해 열어 처음 열린 형식으로 다룬다 — 여러 형식으로 읽히는 파일을 정한 형식으로 열도록([iso]). 암호화는 두 가지를 다룬다(RAR): 항목 목록까지 암호화한 아카이브는 열 때 비밀번호를 받아 열리는지로, 내용만 암호화한 아카이브는 추출 전에 암호화된 항목 하나를 출력 없이 풀어 보아 확인한다. RAR4는 비밀번호 검증값이 없어 틀린 비밀번호가 데이터·CRC 오류로만 드러나므로 손상과 구분하지 않는다('틀렸거나 손상'). 추출 중에는 확인한 비밀번호만 주므로 항목마다 다른 비밀번호를 쓴 아카이브는 지원 범위 밖이다(맞지 않는 항목은 풀 수 없는 항목으로 실패). */
class SevenZipArchiveExtractor(
    private val names: (String) -> ArchiveNameRole?,
    private val formats: List<ArchiveFormat>,
) : ArchiveExtractor {

    override fun nameRoleOf(fileName: String): ArchiveNameRole? = names(fileName)

    override fun measure(path: String, passwords: ArchivePasswordSession, scope: ExtractionScope): ArchiveSize =
        withArchive(path, passwords) { archive ->
            val files = (0 until archive.numberOfItems).filter { i ->
                val kind = entryKindOf(archive, i)
                kind !is SevenZipEntryKind.Folder && scope.pathOf(i, kind.path) != null
            }
            val knownSizes = files.mapNotNull { knownBytesOf(archive, it) }
            ArchiveSize(knownBytesSumOf(knownSizes, File(path).name), files.size, files.size - knownSizes.size)
        }

    override fun entries(path: String, passwords: ArchivePasswordSession): List<ArchiveEntryInfo> =
        withArchive(path, passwords) { archive -> (0 until archive.numberOfItems).map { entryInfoOf(archive, it) } }

    override fun extract(path: String, writer: ArchiveEntryWriter, passwords: ArchivePasswordSession, tracker: ByteProgressTracker, scope: ExtractionScope) {
        withArchive(path, passwords) { archive ->
            // 암호화된 항목이 있으면 출력을 만들기 전에 비밀번호를 확인해 둔다 — 추출 중 라이브러리가 묻는 비밀번호는 확인된 것만 준다
            passwordCheckIndexOf(archive, scope)?.let { index -> passwords.verifiedPassword { candidate -> checkPassword(archive, index, candidate, passwords.reportChecking) } }
            SevenZipExtractCallback({ scopedEntryOf(archive, it, scope) }, { entryKindOf(archive, it).path }, { knownBytesOf(archive, it) }, { passwords.verified }, writer, tracker).use { callback ->
                runCollectingFailure(callback) { archive.extract(indicesOf(scope), false, callback) }
            }
        }
    }

    private fun indicesOf(scope: ExtractionScope): IntArray? = when (scope) {
        ExtractionScope.Whole -> null
        is ExtractionScope.Selected -> scope.indices
    }

    /**
     * @param index 항목 번호. 라이브러리가 풀겠다고 알린 항목이므로 [scope] 안에 있다
     */
    private fun scopedEntryOf(archive: IInArchive, index: Int, scope: ExtractionScope): SevenZipEntryKind {
        val kind = entryKindOf(archive, index)
        // 라이브러리는 넘긴 번호만 풀겠다고 알린다 — 범위 밖 항목이 오면 라이브러리 계약 위반(로직 오류)이다
        return kind.at(checkNotNull(scope.pathOf(index, kind.path)) { "범위 밖의 항목($index)을 풀겠다고 알렸다" })
    }

    /** [block]이 입출력 실패로 끝났을 때 입력을 읽다 난 실패가 있으면 그 실패로 알린다 — 라이브러리가 감싼 예외나, 읽지 못해 생긴 항목 결과 오류 대신 원인을 알리도록. */
    private fun <T> withArchive(path: String, passwords: ArchivePasswordSession, block: (IInArchive) -> T): T {
        loadSevenZip()
        val file = File(path)
        return inputOf(file).use { input ->
            openArchive(input, passwords, file.name).use { archive ->
                checkVolumes(archive, input, file.name)
                try {
                    block(archive)
                } catch (e: IOException) {
                    throw input.readFailure ?: e
                }
            }
        }
    }

    private fun inputOf(file: File): SevenZipInput = when (names(file.name)?.set?.layout) {
        VolumeLayout.NUMBERED -> SevenZipInput.Numbered(numberedVolumesOf(file))
        VolumeLayout.SELF_LOCATING, null -> SevenZipInput.SelfLocating(file)
    }

    private fun openArchive(input: SevenZipInput, passwords: ArchivePasswordSession, name: String): IInArchive {
        for (format in formats) openAs(format, input, passwords)?.let { return it }
        input.missingVolume?.let { throw MissingArchiveVolumeException(name, it) }
        throw LocalFailureException(FailureReason.UnreadableArchive(name))
    }

    /** 열기에 성공해도 검사한다 — 볼륨이 빠진 분할 압축이 있는 볼륨까지로 열려, 빠진 볼륨에 든 항목 없이 풀리지 않도록. */
    private fun checkVolumes(archive: IInArchive, input: SevenZipInput, name: String) {
        val missing = input.missingVolume ?: return
        val errorFlags = archive.getArchiveProperty(PropID.ERROR_FLAGS) as? Int ?: 0
        if (archive.getArchiveProperty(PropID.ERROR) != null || errorFlags != 0) throw MissingArchiveVolumeException(name, missing)
    }

    /** 목록 암호화는 검증값이 없는 형식(RAR4)도 있어, 비밀번호를 준 뒤의 열기 실패는 '틀렸거나 손상'으로 본다. */
    private fun openAs(format: ArchiveFormat, input: SevenZipInput, passwords: ArchivePasswordSession): IInArchive? {
        val first = SevenZipOpenCallback(passwords.verified, input)
        try {
            return SevenZip.openInArchive(format, input.stream(), first)
        } catch (e: SevenZipException) {
            // 기기 입출력 실패가 "이 형식이 아님"으로 보이지 않도록 입력의 실패를 먼저 본다
            input.readFailure?.let { throw it }
            // 확인된 비밀번호로도 열지 못했으면 아래 verifiedPassword가 그 비밀번호를 그대로 돌려줘 다시 열기가 실패로 끝난다
            if (!first.passwordRequested) return null
        }
        val password = passwords.verifiedPassword { candidate ->
            try {
                SevenZip.openInArchive(format, input.stream(), SevenZipOpenCallback(candidate, input)).close()
                PasswordCheck.ACCEPTED
            } catch (e: SevenZipException) {
                PasswordCheck.WRONG_OR_DAMAGED
            }
        }
        return SevenZip.openInArchive(format, input.stream(), SevenZipOpenCallback(password, input))
    }

    private fun passwordCheckIndexOf(archive: IInArchive, scope: ExtractionScope): Int? =
        passwordCheckEntryOf(
            (0 until archive.numberOfItems).filter { isEncryptedFileIn(archive, it, scope) },
        ) { knownBytesOf(archive, it) }

    private fun isEncryptedFileIn(archive: IInArchive, index: Int, scope: ExtractionScope): Boolean {
        val kind = entryKindOf(archive, index)
        return kind is SevenZipEntryKind.File && scope.pathOf(index, kind.path) != null && archive.getProperty(index, PropID.ENCRYPTED) == true
    }

    private fun checkPassword(archive: IInArchive, index: Int, candidate: String, reportChecking: () -> Unit): PasswordCheck {
        val callback = SevenZipPasswordCheckCallback(candidate, reportChecking)
        runCollectingFailure(callback) { archive.extract(intArrayOf(index), false, callback) }
        // 결과 없이 끝난 추출은 라이브러리 계약 위반(로직 오류)이다
        return checkNotNull(callback.result) { "비밀번호 확인 추출이 항목 결과 없이 끝났다" }
    }

    private fun runCollectingFailure(callback: FailureRecordingCallback, extract: () -> Unit) {
        try {
            extract()
        } catch (e: SevenZipException) {
            throw callback.failure ?: e
        }
        // 라이브러리가 콜백의 실패를 항목 결과로만 바꾸고 계속한 경우에도 성공으로 끝내지 않는다
        callback.failure?.let { throw it }
    }

    companion object {
        fun rar(): SevenZipArchiveExtractor = SevenZipArchiveExtractor(::rarNameRoleOf, listOf(ArchiveFormat.RAR, ArchiveFormat.RAR5))

        fun sevenZip(): SevenZipArchiveExtractor = SevenZipArchiveExtractor(::sevenZipNameRoleOf, listOf(ArchiveFormat.SEVEN_ZIP))

        /** UDF와 ISO9660을 함께 담은 이미지(Windows 설치 이미지 등)는 실제 내용이 UDF 쪽에 있어 UDF를 먼저 연다. */
        fun iso(): SevenZipArchiveExtractor = SevenZipArchiveExtractor({ singleFileRoleOf(it, ".iso") }, listOf(ArchiveFormat.UDF, ArchiveFormat.ISO))
    }
}

/** 라이브러리 없이 검증할 수 있도록 아카이브 대신 항목 판별·크기 함수를 받는다. 라이브러리가 진행을 알릴 때([setCompleted])마다 지금 진행을 다시 보고한다 — solid RAR은 건너뛴 항목도 출력 없이 끝까지 푸는데 그동안 기록이 없어, 기록할 때의 보고만으로는 작업 취소가 듣지 않는다(진행 보고가 취소를 확인하는 자리이므로). 비밀번호를 물으면 확인된 비밀번호만 준다 — 확인하지 않은 비밀번호로 출력을 만들지 않도록. */
internal class SevenZipExtractCallback(
    private val entryOf: (Int) -> SevenZipEntryKind,
    private val skippedPathOf: (Int) -> String,
    private val sizeOf: (Int) -> Long?,
    private val verifiedPassword: () -> String?,
    private val writer: ArchiveEntryWriter,
    private val tracker: ByteProgressTracker,
) : IArchiveExtractCallback, ICryptoGetTextPassword, FailureRecordingCallback, Closeable {

    private val recorder = FailureRecorder()

    override val failure: Throwable? get() = recorder.failure

    override fun cryptoGetTextPassword(): String = recorder.record {
        verifiedPassword() ?: throw LocalFailureException(FailureReason.ArchivePasswordUnverifiable)
    }

    private var currentOutputStream: OutputStream? = null
    private var currentPath = ""
    private var currentItemBytes: Long? = null

    override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? = recorder.record {
        if (extractAskMode != ExtractAskMode.EXTRACT) {
            // 건너뛰는 항목도 결과가 온다 — 앞 항목의 경로가 남아 그 결과의 실패가 다른 항목을 가리키지 않도록 지금 항목을 바꾼다
            currentPath = skippedPathOf(index)
            currentItemBytes = null
            return@record null
        }
        val entry = entryOf(index)
        currentPath = entry.path
        when (entry) {
            is SevenZipEntryKind.Folder -> { currentItemBytes = null; writer.createFolder(entry.path); null }
            is SevenZipEntryKind.File -> openFile(entry.path, sizeOf(index))
            is SevenZipEntryKind.Link -> { currentItemBytes = null; writer.skipLink(entry.path, sizeOf(index)); null }
        }
    }

    override fun prepareOperation(extractAskMode: ExtractAskMode) {}

    /** 결과는 마지막 [getStream] 항목의 것이다(SevenZipJBinding 계약). OK가 아니면 그 항목에서 멈추고, 출력을 연 항목이 OK로 끝나야 그 몫을 확정한다. */
    override fun setOperationResult(extractOperationResult: ExtractOperationResult) = recorder.record {
        val output = currentOutputStream
        currentOutputStream = null
        output?.close()
        if (extractOperationResult != ExtractOperationResult.OK) throw LocalFailureException(FailureReason.UnreadableArchiveEntry(currentPath, extractOperationResult.name))
        if (output != null) tracker.onFileCompleted(currentPath, currentItemBytes)
    }

    override fun setTotal(total: Long) {}
    override fun setCompleted(complete: Long) = recorder.record { tracker.reportCurrent(currentPath, currentItemBytes) }

    override fun close() {
        val output = currentOutputStream ?: return
        currentOutputStream = null
        output.close()
        if (failure is CancellationException) writer.discardFile(currentPath)
    }

    private fun openFile(path: String, size: Long?): ISequentialOutStream? {
        currentItemBytes = size
        val output = writer.openFile(path, size) ?: return null
        currentOutputStream = output
        tracker.startFile()
        return ISequentialOutStream { data ->
            recorder.record {
                output.write(data)
                tracker.addBytes(data.size.toLong(), path, size)
                data.size
            }
        }
    }
}

internal fun loadSevenZip(initialize: () -> Unit = SevenZip::initSevenZipFromPlatformJAR) {
    try {
        initialize()
    } catch (e: SevenZipNativeInitializationException) {
        throw LocalFailureException(FailureReason.ArchiveLibraryUnavailable, e)
    }
}

/** 목록과 추출이 같은 기준으로 크기를 모르는 항목을 가르도록 한 곳에 둔다. */
private fun knownBytesOf(archive: IInArchive, index: Int): Long? = (archive.getProperty(index, PropID.SIZE) as? Long)?.takeIf { it >= 0 }

private fun entryInfoOf(archive: IInArchive, index: Int): ArchiveEntryInfo {
    val kind = entryKindOf(archive, index)
    return ArchiveEntryInfo(
        path = kind.path,
        kind = when (kind) {
            is SevenZipEntryKind.Folder -> ArchiveEntryKind.FOLDER
            is SevenZipEntryKind.File -> ArchiveEntryKind.FILE
            is SevenZipEntryKind.Link -> ArchiveEntryKind.LINK
        },
        sizeBytes = knownBytesOf(archive, index),
        lastModifiedMillis = (archive.getProperty(index, PropID.LAST_MODIFICATION_TIME) as? Date)?.time,
        isEncrypted = archive.getProperty(index, PropID.ENCRYPTED) == true,
    )
}

private fun entryKindOf(archive: IInArchive, index: Int): SevenZipEntryKind =
    sevenZipEntryKindOf(archive.getProperty(index, PropID.IS_FOLDER), archive.getProperty(index, PropID.PATH), isLinkEntry(archive, index))

private fun isLinkEntry(archive: IInArchive, index: Int): Boolean =
    isSevenZipLink(
        symLink = archive.getProperty(index, PropID.SYM_LINK),
        hardLink = archive.getProperty(index, PropID.HARD_LINK),
        posixAttrib = archive.getProperty(index, PropID.POSIX_ATTRIB),
        attributes = archive.getProperty(index, PropID.ATTRIBUTES),
    )

/** 목록·추출이 같은 규칙으로 항목을 고르도록 한 곳에 두고, 라이브러리 없이 검증할 수 있도록 속성 값만 받는다. 경로가 없는 항목은 놓을 위치를 정할 수 없어 실패로 알린다. 링크 판별을 폴더 표시보다 먼저 본다 — 디렉터리 링크·정션은 폴더로도 표시된다. */
internal fun sevenZipEntryKindOf(isFolder: Any?, path: Any?, isLink: Boolean): SevenZipEntryKind {
    if (path !is String) throw LocalFailureException(FailureReason.ArchiveEntryNameUnreadable)
    val normalized = path.replace('\\', '/')
    return when {
        isLink -> SevenZipEntryKind.Link(normalized)
        isFolder as? Boolean == true -> SevenZipEntryKind.Folder(normalized)
        else -> SevenZipEntryKind.File(normalized)
    }
}

/**
 * 항목 속성이 링크(심볼릭·하드 링크)를 나타내는지 판별한다. 형식마다 링크를 알리는 속성이 달라 알 수 있는 속성을 모두 본다:
 * RAR5는 SYM_LINK(Windows 링크·정션 포함)·HARD_LINK, ISO Rock Ridge는 SYM_LINK·POSIX_ATTRIB, p7zip이 만든 7z는 ATTRIBUTES의 위쪽 16비트에 담은 Unix 모드(0x8000 표시).
 * 형식이 알리지 않는 속성은 null이라 링크로 보지 않는다. 링크 정보를 알리지 않는 형식(RAR4의 Unix 링크, UDF)의 링크는 판별할 수 없다(지원 범위 밖).
 * RAR5의 복사 링크(COPY_LINK)는 라이브러리가 가리키는 파일의 내용으로 풀므로 링크로 보지 않는다.
 * 라이브러리 없이 검증할 수 있도록 속성 값만 받는다. 지원: 속성 값 단위 테스트로만 확인한 판별(기기 확인은 #435).
 * @param symLink 항목의 SYM_LINK 속성 값(링크 대상 경로)
 * @param hardLink 항목의 HARD_LINK 속성 값(링크 대상 경로)
 * @param posixAttrib 항목의 POSIX_ATTRIB 속성 값(Unix 모드)
 * @param attributes 항목의 ATTRIBUTES 속성 값(Windows 속성, 0x8000이면 위쪽 16비트가 Unix 모드)
 * @return 링크 항목이면 true
 */
internal fun isSevenZipLink(symLink: Any?, hardLink: Any?, posixAttrib: Any?, attributes: Any?): Boolean =
    isLinkTarget(symLink) || isLinkTarget(hardLink) ||
        (posixAttrib as? Int)?.let(::isSymlinkMode) == true ||
        (attributes as? Int)?.let(::isUnixExtendedSymlink) == true

/**
 * 링크 대상 속성 값이 링크를 나타내는지 판별한다. 링크가 아닌 항목은 형식에 따라 null이나 빈 문자열이다.
 * @return 비어 있지 않은 대상 경로면 true
 */
private fun isLinkTarget(target: Any?): Boolean = (target as? String)?.isNotEmpty() == true

private fun isUnixExtendedSymlink(attributes: Int): Boolean =
    (attributes and FILE_ATTRIBUTE_UNIX_EXTENSION) != 0 && isSymlinkMode(attributes ushr 16)

/** 7-Zip이 Windows 속성의 위쪽 16비트에 Unix 모드를 담았음을 나타내는 표시. */
private const val FILE_ATTRIBUTE_UNIX_EXTENSION = 0x8000

internal sealed interface SevenZipEntryKind {

    val path: String

    data class Folder(override val path: String) : SevenZipEntryKind

    data class File(override val path: String) : SevenZipEntryKind

    data class Link(override val path: String) : SevenZipEntryKind

    fun at(path: String): SevenZipEntryKind = when (this) {
        is Folder -> copy(path = path)
        is File -> copy(path = path)
        is Link -> copy(path = path)
    }
}
