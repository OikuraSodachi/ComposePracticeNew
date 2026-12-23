package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.NavigateResult

interface PathNavigator {
    /**
     * 검증에 실패하면 현재 경로를 바꾸지 않고 [NavigateResult.Rejected]를 돌려준다.
     * 거부는 구현체가 [OperationNoticeReporter]로 거부할 때마다 알린다 — 호출자는 알리지 않는다. 같은 거부를 여러 번 하면 알림도 그 수만큼 차례로 보인다.
     */
    suspend fun navigate(path: String): NavigateResult
}
