package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.DestinationConflicts
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.StorageNameMatching

/**
 * 지원: 확인할 때 목록에 드러난 항목만 충돌로 판정한다. 그 밖은 범위 밖이다(예: 확인한 뒤 서버에 생긴 같은 이름의 파일,
 * 열지 못한 폴더를 성공 응답과 빈 목록으로 답하는 저장소에서 목록에 드러나지 않은 항목).
 */
class ConflictCheckUseCase(
    private val notices: OperationNoticeReporter,
    private val nameMatching: StorageNameMatching,
) {

    @Volatile
    private var lastListingKeys: ListingMatchKeys? = null

    internal fun <T> findUploadConflicts(items: List<T>, destination: FileNavigatorUseCase, nameOf: (T) -> String): DestinationConflicts<T>? {
        val listing = verifiedOrReject(destination.verifiedListing()) ?: return null
        return DestinationConflicts(listing.request.path, ConflictRules.existingNameConflicts(items, namesOf(listing.items), nameOf, matchKeyIn(listing)))
    }

    /**
     * 확인된 목록에 [targetPath] 항목이 없으면(이름 변경을 시작한 뒤 다른 폴더로 이동한 경우 등) 그 항목의 폴더 목록이 아니므로 판정하지 않는다.
     * @return 겹치는 방식. 그 항목의 폴더 목록을 확인하지 못했으면 거부를 알리고 null
     */
    fun findRenameConflict(
        targetPath: String,
        targetIsDirectory: Boolean,
        newName: String,
        folder: FileNavigatorUseCase,
    ): RenameConflict? {
        val listing = verifiedOrReject(listingContaining(folder, targetPath)) ?: return null
        return renameConflictAmong(listing, targetPath, targetIsDirectory, newName)
    }

    /**
     * [findRenameConflict]와 같은 판정을 하되, 목록을 확인하지 못했어도 거부를 알리지 않는다.
     * @return 겹치는 방식. 그 항목의 폴더 목록을 확인하지 못했으면 null
     */
    fun previewRenameConflict(
        targetPath: String,
        targetIsDirectory: Boolean,
        newName: String,
        folder: FileNavigatorUseCase,
    ): RenameConflict? = listingContaining(folder, targetPath)?.let { listing ->
        renameConflictAmong(listing, targetPath, targetIsDirectory, newName)
    }

    /** 내용 보기가 읽은 목록([folder])으로 판정한다. 압축 파일 안의 이름은 대소문자를 구별해 그대로 비교한다. */
    fun findArchiveRenameConflict(folder: ArchiveFolder, key: ArchiveEntryKey, newName: String): RenameConflict {
        val target = requireNotNull(folder.entries.firstOrNull { it.key == key }) { "폴더에 없는 키로 이름 충돌을 판정할 수 없다" }
        return ConflictRules.renameConflict(
            targetIsDirectory = target.isDirectory,
            newName = newName,
            siblings = folder.entries,
            matchKeyOf = { it },
            isTarget = { it.key == key },
            nameOf = { it.name },
            isDirectoryOf = { it.isDirectory },
        )
    }

    /**
     * [folder]의 현재 폴더에 새로 만들 항목의 기본 이름을 제안한다. 같은 이름이 있으면 `이름 (n)` 형태로 겹치지 않는 이름을 고른다.
     * 목록을 확인하지 못했으면 거부를 알리지 않고 번호 없이 제안한다.
     * @param extension 점을 포함한 확장자(없으면 빈 문자열)
     * @return 제안할 이름(확장자 제외)
     */
    fun suggestNewEntryName(baseName: String, extension: String, folder: FileNavigatorUseCase): String =
        freeBaseName(folder.verifiedListing(), baseName, extension)

    /**
     * [siblingPath] 항목이 있는 폴더에 새로 만들 항목(예: 그 항목들의 압축 파일)의 기본 이름을 제안한다.
     * 확인된 목록에 [siblingPath]가 없으면 그 폴더의 목록이 아니므로 번호 없이 제안한다. 거부는 알리지 않는다.
     * @param extension 점을 포함한 확장자(없으면 빈 문자열)
     * @param folder [siblingPath]가 있는 폴더를 탐색 중인 FileNavigatorUseCase
     * @return 제안할 이름(확장자 제외)
     */
    fun suggestNameBeside(siblingPath: String, baseName: String, extension: String, folder: FileNavigatorUseCase): String =
        freeBaseName(listingContaining(folder, siblingPath), baseName, extension)

    private fun freeBaseName(listing: DirectoryListing.Loaded?, baseName: String, extension: String): String =
        listing?.let { ConflictRules.firstFreeBaseName(baseName, extension, namesOf(it.items), matchKeyIn(it)) } ?: baseName

    private fun listingContaining(folder: FileNavigatorUseCase, targetPath: String): DirectoryListing.Loaded? =
        folder.verifiedListing()?.takeIf { listing -> listing.items.any { it.path == targetPath } }

    private fun verifiedOrReject(listing: DirectoryListing.Loaded?): DirectoryListing.Loaded? =
        listing ?: null.also { notices.report(NoticeMessage.DestinationUnverified) }

    private fun renameConflictAmong(
        listing: DirectoryListing.Loaded,
        targetPath: String,
        targetIsDirectory: Boolean,
        newName: String,
    ): RenameConflict = ConflictRules.renameConflict(
        targetIsDirectory = targetIsDirectory,
        newName = newName,
        siblings = listing.items,
        matchKeyOf = matchKeyIn(listing),
        isTarget = { it.path == targetPath },
        nameOf = { it.name },
        isDirectoryOf = { it.isDirectory },
    )

    private fun matchKeyIn(listing: DirectoryListing.Loaded): (String) -> String {
        val keys = keysOf(listing)
        return { name -> keys.byName[name] ?: nameMatching.matchKeyOf(name, listing.request.path) }
    }

    private fun keysOf(listing: DirectoryListing.Loaded): ListingMatchKeys =
        lastListingKeys?.takeIf { it.listing === listing }
            ?: ListingMatchKeys(listing, listing.items.associate { it.name to nameMatching.matchKeyOf(it.name, listing.request.path) })
                .also { lastListingKeys = it }

    private fun namesOf(items: List<FileHolderItem>): List<String> = items.map { it.name }

    private class ListingMatchKeys(val listing: DirectoryListing.Loaded, val byName: Map<String, String>)
}
