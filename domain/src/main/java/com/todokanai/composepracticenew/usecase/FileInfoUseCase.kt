package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.SizeMeasurement
import com.todokanai.composepracticenew.repository.FileInfoRepository
import com.todokanai.composepracticenew.repository.StoragePathRules

/**
 * 선택 항목의 정보(속성, 하위 항목을 포함한 크기, 폴더의 하위 항목 수)를 구한다.
 * 목록 조회 결과의 값(크기·종류·수정 시각)은 쓰지 않고 저장소에서 다시 읽는다 — 목록 조회 뒤 바뀐 항목의 옛 값이 지금 값으로 보이지 않도록.
 * @param paths 항목의 상위 폴더를 구하는 StoragePathRules 구현체. [repo]와 같은 저장소의 경로 규칙이어야 한다 — 다른 저장소의 규칙이면 상위를 찾지 못해 위치가 없는 것으로 보인다
 */
class FileInfoUseCase(
    private val repo: FileInfoRepository,
    private val paths: StoragePathRules
) {

    fun locationOf(item: FileHolderItem): String? = paths.getParentPath(item.path)

    suspend fun readAttributes(item: FileHolderItem): IoResult<ItemAttributes> = repo.readAttributes(item.path)

    /**
     * [items]의 크기 합을 저장소에서 측정한다.
     * 선택 항목마다의 크기를 더한 값이다 — 선택이 서로 겹치는 내용을 가리키면(폴더와 그 폴더를 가리키는 링크) 겹친 만큼 두 번 더한다.
     * @return 크기 합. 읽지 못한 항목이 있으면 [SizeMeasurement.LowerBound]
     */
    suspend fun measureSize(items: List<FileHolderItem>): IoResult<SizeMeasurement> = repo.measureSize(items.map { it.path })

    suspend fun countChildren(directory: FileHolderItem): IoResult<Int> = repo.countChildren(directory.path)
}
