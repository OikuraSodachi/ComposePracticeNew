package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.data.notice.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository
import com.todokanai.composepracticenew.repository.ConnectFailureAlerts
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository
import com.todokanai.composepracticenew.repository.ConnectionLossNotices
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationNoticeRepository
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.OperationQuestionRepository
import com.todokanai.composepracticenew.repository.OperationQuestions
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.ProgressRepository
import com.todokanai.composepracticenew.repository.ProgressTracker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class NoticeModule {
    @Binds
    abstract fun bindProgressRepository(impl: ProgressTracker): ProgressRepository

    @Binds
    abstract fun bindProgressReporter(impl: ProgressTracker): ProgressReporter

    @Binds
    abstract fun bindOperationNoticeRepository(impl: OperationNotices): OperationNoticeRepository

    @Binds
    abstract fun bindOperationNoticeReporter(impl: OperationNotices): OperationNoticeReporter

    @Binds
    abstract fun bindOperationQuestionAsker(impl: OperationQuestions): OperationQuestionAsker

    @Binds
    abstract fun bindOperationQuestionRepository(impl: OperationQuestions): OperationQuestionRepository

    @Binds
    abstract fun bindConnectionLossNoticeRepository(impl: ConnectionLossNotices): ConnectionLossNoticeRepository

    @Binds
    abstract fun bindConnectionLossNoticeReporter(impl: ConnectionLossNotices): ConnectionLossNoticeReporter

    @Binds
    abstract fun bindConnectFailureAlertRepository(impl: ConnectFailureAlerts): ConnectFailureAlertRepository

    @Binds
    abstract fun bindConnectFailureAlertReporter(impl: ConnectFailureAlerts): ConnectFailureAlertReporter

    @Binds
    abstract fun bindConnectAttemptListener(impl: ConnectFailureAlerts): ConnectAttemptListener
}
