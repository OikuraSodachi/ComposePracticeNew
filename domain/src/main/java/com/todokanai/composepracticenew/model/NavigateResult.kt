package com.todokanai.composepracticenew.model

/**
 * 경로 이동 요청의 결과. 받는 쪽은 이동 뒤에 할 일이 있을 때만 [Navigated]인지 보고, 거부는 알리지 않는다(CLAUDE.md Global State).
 */
enum class NavigateResult {
    /** 현재 경로가 요청한 경로로 바뀌었다. */
    Navigated,

    /** 구현체가 이동을 거부했다(읽을 수 없는 폴더, 다룰 수 없는 경로 등). 현재 경로는 그대로다. */
    Rejected
}
