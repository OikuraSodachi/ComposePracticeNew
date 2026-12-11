package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.OperationNoticeKind
import com.todokanai.composepracticenew.model.OperationNotice as DomainOperationNotice

@Immutable
data class OperationNotice(val kind: OperationNoticeKind, val message: UiText) {
    companion object {
        fun from(notice: DomainOperationNotice) = OperationNotice(notice.kind, noticeTextOf(notice.message))
    }
}
