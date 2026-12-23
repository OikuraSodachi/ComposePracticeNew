package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

class AllFilesAccessUseCase(private val notices: OperationNoticeReporter) {

    fun reportSettingsUnavailable() {
        notices.report(NoticeMessage.AllFilesAccessSettingsUnavailable)
    }
}
