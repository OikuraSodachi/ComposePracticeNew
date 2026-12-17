package com.todokanai.composepracticenew.model

data class OperationNotice(val message: NoticeMessage) {
    val kind: OperationNoticeKind get() = message.kind
}

enum class OperationNoticeKind {
    /** 작업이 실패했거나, 실행 전에 거부됐다. */
    FAILURE,

    COMPLETION
}
