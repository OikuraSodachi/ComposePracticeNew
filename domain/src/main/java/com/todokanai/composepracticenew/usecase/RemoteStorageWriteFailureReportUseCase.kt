package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter

/** 저장·삭제 결과를 받은 화면이 실패를 알림함에 맡기기 위해 제공하는 UseCase. */
class RemoteStorageWriteFailureReportUseCase(private val reporter: RemoteStorageWriteFailureReporter) {
    /** 화면 호스트가 화면이 보일 때 꺼내 알리므로, 맡긴 화면이 그사이 사라져도 알림이 남는다. */
    fun report(alert: RemoteStorageWriteFailureAlert) = reporter.report(alert)
}
