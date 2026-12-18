package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationNoticeKind
import com.todokanai.composepracticenew.model.kind
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal class RecordingOperationNotices : OperationNoticeReporter {
    val failures = mutableListOf<NoticeMessage>()

    val completions = mutableListOf<NoticeMessage>()

    override fun report(message: NoticeMessage) {
        when (message.kind) {
            OperationNoticeKind.FAILURE -> failures += message
            OperationNoticeKind.COMPLETION -> completions += message
        }
    }
}
