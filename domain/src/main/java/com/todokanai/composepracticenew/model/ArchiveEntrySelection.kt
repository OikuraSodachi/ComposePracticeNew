package com.todokanai.composepracticenew.model

class ArchiveContents(val root: ArchiveFolder, val listing: ArchiveListingId)

/**
 * 항목의 순서·경로·종류·크기·수정 시각·암호화 여부가 모두 같은 목록이면 같고, 하나라도 다르면 다르다.
 * @param digest 구현이 정하는 값. 같음 비교에만 쓴다
 */
data class ArchiveListingId(val digest: String)

/**
 * 폴더를 고르면 그 아래 항목 전체를 고른 것이다.
 * @param archivePath 분할 압축이면 시작 볼륨의 경로
 * @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터). 루트면 빈 목록
 */
data class ArchiveEntrySelection<out K : ArchiveEntryKey>(
    val archivePath: String,
    val listing: ArchiveListingId,
    val folderNames: List<String>,
    val keys: NonEmptySet<K>,
)

/** @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터). 루트면 빈 목록 */
data class ArchiveEntryTarget(
    val archivePath: String,
    val listing: ArchiveListingId,
    val folderNames: List<String>,
    val key: ArchiveEntryKey.Placed,
)
