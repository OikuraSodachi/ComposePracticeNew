package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import kotlinx.coroutines.flow.StateFlow

interface FileNavigatorRepository {
    /** 저장소 선택 화면처럼 탐색 중인 경로가 없으면 null이다. */
    val currentPath: StateFlow<String?>
    val listingRequest: StateFlow<ListingRequest?>
    val directoryListing: StateFlow<DirectoryListing>
    /**
     * 검증에 실패하면 현재 경로를 바꾸지 않고 [NavigateResult.Rejected]를 돌려준다.
     * 거부는 구현체가 [OperationNoticeReporter]로 거부할 때마다 알린다 — 호출자는 알리지 않는다. 같은 거부를 여러 번 하면 알림도 그 수만큼 차례로 보인다.
     */
    suspend fun navigate(path: String): NavigateResult
    /** 현재 경로의 목록을 새 요청으로 다시 조회한다. */
    fun refresh()
}
