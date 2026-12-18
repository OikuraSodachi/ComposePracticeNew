package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import java.io.IOException

private val UnexpectedLeftoverReport = object : OperationNoticeReporter {
    override fun report(message: NoticeMessage) = throw AssertionError("예상하지 못한 정리 실패 알림: $message")
}

internal val UnexpectedLeftoverDiscarder = LeftoverDiscarder(UnexpectedLeftoverReport)

internal const val UNDELETABLE_MESSAGE = "지울 수 없음"

internal val UndeletableLeftoverDiscarder = LeftoverDiscarder(UnexpectedLeftoverReport) { throw IOException(UNDELETABLE_MESSAGE) }
