package com.todokanai.composepracticenew.operation

/** 앱 수명을 지키려고 실패로 바꾼 구현 오류를 기록한다. 기록만 하며 복구하지 않는다. */
fun interface UnexpectedFailureRecorder {
    fun record(error: Throwable)
}
