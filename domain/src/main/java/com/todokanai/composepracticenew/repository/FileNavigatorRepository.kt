package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import kotlinx.coroutines.flow.StateFlow

interface FileNavigatorRepository : PathNavigator {
    /** 저장소 선택 화면처럼 탐색 중인 경로가 없으면 null이다. */
    val currentPath: StateFlow<String?>
    val listingRequest: StateFlow<ListingRequest?>
    val directoryListing: StateFlow<DirectoryListing>
    /** 현재 경로의 목록을 새 요청으로 다시 조회한다. */
    fun refresh()
}
