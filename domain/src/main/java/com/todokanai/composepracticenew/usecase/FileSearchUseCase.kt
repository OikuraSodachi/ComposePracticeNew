package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.SearchBatch
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile

class FileSearchUseCase(
    private val repo: FileSearchRepository,
    private val storage: StorageVolumeRepository,
    private val nav: FileNavigatorRepository,
    private val paths: StoragePathRules
) {

    companion object {
        const val MAX_RESULTS = 1_000
    }

    /**
     * 지금 알려진 모든 저장소 볼륨 아래에서 이름이 [query]와 맞는 항목을 찾는다.
     * 맞는 항목이 [MAX_RESULTS]를 넘으면 상한까지만 내보내고 훑기를 멈춘다.
     * @return 찾는 대로 내보내는 결과 묶음 Flow. 상한을 넘으면 [SearchBatch.limitReached] 묶음을 마지막으로 내보내고 완료된다.
     * 검색할 저장소 볼륨이 없으면 null — 아무것도 훑지 않은 것이 결과 없음으로 보이지 않게 한다
     */
    fun search(query: SearchQuery): Flow<SearchBatch>? {
        val roots = storage.storageList.value.map { it.path }.distinct()
        if (roots.isEmpty()) return null
        return repo.search(roots, query).limitedTo(MAX_RESULTS)
    }

    fun locationOf(item: FileHolderItem): String? = paths.getParentPath(item.path)

    /** 찾은 뒤 지워졌거나 처음부터 읽지 못한 폴더면 이동하지 않는다. */
    suspend fun openFolder(folder: FileHolderItem): NavigateResult = nav.navigate(folder.path)

    /**
     * [item]이 들어 있는 폴더로 이동한다.
     * 상위 폴더가 없는 항목([locationOf]가 null)은 열 위치가 없으므로 부르지 않는다 — 부르면 구현 오류로 실패한다.
     */
    suspend fun openLocation(item: FileHolderItem): NavigateResult {
        val location = checkNotNull(locationOf(item)) { "상위 폴더가 없는 항목의 위치는 열 수 없다: ${item.path}" }
        return nav.navigate(location)
    }

    private fun Flow<SearchBatch>.limitedTo(max: Int): Flow<SearchBatch> = flow {
        var remaining = max
        emitAll(this@limitedTo.transformWhile { batch ->
            val overflow = batch.found.size > remaining
            val kept = if (overflow) batch.found.take(remaining) else batch.found
            remaining -= kept.size
            emit(SearchBatch(kept, batch.unreadable, limitReached = overflow))
            !overflow
        })
    }
}
