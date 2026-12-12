package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason

/** [nameRoleOf]가 역할을 주는 이름은 형식 간 서로 배타적이어야 한다 — [matchOf]가 처음 맞는 추출기를 고르므로 겹치면 등록 순서로 형식이 갈린다. 이름으로 알아낼 수 없는 번호 분할의 마지막 볼륨은 범위 밖이다([numberedVolumesOf]). 읽지 못하는 아카이브는 IOException으로 알린다 — 호출부는 IOException만 실패 결과로 바꾸므로(localIo), 라이브러리가 입력 결함을 다른 예외로 알리면 구현체가 IOException으로 바꾼다. */
interface ArchiveExtractor {

    /** 파일을 읽지 않으므로 이름과 내용이 다른 파일도 역할을 받을 수 있으며, 그런 파일은 [measure]·[entries]·[extract]에서 실패로 끝난다. */
    fun nameRoleOf(fileName: String): ArchiveNameRole?

    /**
     * 추출 전 진행률 계산에 필요한 총 바이트·파일 수를 산정한다. 아카이브가 크기를 알려주지 않는 항목은 따로 센다.
     * 항목 종류와 크기만 읽는다 — 내용 보기가 표시하려고 읽는 값([entries])과 따로 둔다.
     * 항목 목록까지 암호화한 아카이브는 목록을 읽으려고 [passwords]로 비밀번호를 받는다.
     * @param passwords 이 아카이브의 비밀번호를 묻고 확인한 것을 기억하는 세션([extract]와 같은 것을 넘긴다)
     * @param scope 셀 항목([extract]와 같은 것을 넘긴다)
     * @return [scope] 안에서 크기를 아는 항목의 바이트 합, 파일 개수(폴더 제외, 링크 포함), 크기를 모르는 파일 개수
     */
    fun measure(path: String, passwords: ArchivePasswordSession, scope: ExtractionScope): ArchiveSize

    /** 항목 종류와 크기는 [measure]와 같은 규칙으로 정한다. */
    fun entries(path: String, passwords: ArchivePasswordSession): List<ArchiveEntryInfo>

    /** [measure]가 크기를 모른다고 센 항목은 크기 없이(null) 보고한다. 폴더 항목은 [ArchiveEntryWriter.createFolder], 파일 항목은 [ArchiveEntryWriter.openFile]로만, [scope]가 정한 경로로 만든다 — 위치 검증과 건너뜀 집계는 [writer]가 한다. */
    fun extract(path: String, writer: ArchiveEntryWriter, passwords: ArchivePasswordSession, tracker: ByteProgressTracker, scope: ExtractionScope)
}

/**
 * @param path 라이브러리가 알린 그대로라 루트 밖을 가리키는 경로일 수 있다
 */
data class ArchiveEntryInfo(
    val path: String,
    val kind: ArchiveEntryKind,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
    val isEncrypted: Boolean,
)

enum class ArchiveEntryKind {
    FOLDER,
    FILE,
    /** 지원 범위 밖이다(#424). */
    LINK,
}

data class ArchiveSize(val knownBytes: Long, val fileCount: Int, val unknownSizeCount: Int) {
    init {
        require(knownBytes >= 0) { "아는 크기는 0 이상이어야 한다: $knownBytes" }
        require(unknownSizeCount in 0..fileCount) { "크기를 모르는 파일 수는 0 이상 파일 수 이하여야 한다: $unknownSizeCount / $fileCount" }
    }
}

/** 항목 크기는 헤더 값이라 손상되거나 조작된 아카이브에서는 합이 Long을 넘을 수 있다 — 넘으면 읽지 못하는 아카이브로 알린다. */
internal fun knownBytesSumOf(sizes: Iterable<Long>, archiveName: String): Long =
    try {
        sizes.fold(0L, Math::addExact)
    } catch (e: ArithmeticException) {
        throw LocalFailureException(FailureReason.UnreadableArchive(archiveName))
    }

/** 압축 해제와 내용 조회가 같은 규칙으로 형식을 고르도록 한 곳에 둔다. */
internal fun Collection<ArchiveExtractor>.matchOf(fileName: String): ArchiveMatch? {
    for (extractor in this) extractor.nameRoleOf(fileName)?.let { return ArchiveMatch(extractor, it) }
    return null
}

internal data class ArchiveMatch(val extractor: ArchiveExtractor, val role: ArchiveNameRole)
