package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageItem

/** 루트에 접근할 권한이 없어도 이동은 하며, 그 실패는 목록 조회 실패로 드러난다. */
interface RemoteRootNavigator {

    /** 실패를 결과로 돌려주지 않는다 — 이동하지 못하면(루트 경로 형식과 탐색 저장소의 배선 불일치) 구현 오류로 예외를 던진다. */
    suspend fun navigateToRoot(item: RemoteStorageItem)
}
