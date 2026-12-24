package com.todokanai.composepracticenew.model

data class OperationNotice(val message: NoticeMessage) {
    val kind: OperationNoticeKind get() = message.kind
}

enum class OperationNoticeKind {
    FAILURE,
    COMPLETION
}
