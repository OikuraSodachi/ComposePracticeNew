package com.todokanai.composepracticenew.model

/**
 * 경로 이동 요청의 결과. 거부된 이동을 이동한 것으로 보지 않도록, 이동 뒤에 할 일(검색 닫기, 목록 화면으로 넘어가기 등)은 [Navigated]일 때만 한다.
 */
enum class NavigateResult {
    Navigated,

    Rejected
}
