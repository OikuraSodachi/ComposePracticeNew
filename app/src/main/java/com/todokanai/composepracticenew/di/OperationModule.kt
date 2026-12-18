package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.ProgressReporter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OperationModule {

    @Provides
    @Singleton
    fun provideFileOperationOrchestrator(
        notifier: FileOperationNotifier,
        progressReporter: ProgressReporter,
        notices: OperationNoticeReporter,
        protection: OperationProtection,
        questions: OperationQuestionAsker,
        failureRecorder: UnexpectedFailureRecorder,
        @ApplicationScope appScope: CoroutineScope
    ) = FileOperationOrchestrator(notifier, progressReporter, notices, protection, questions, failureRecorder, appScope)
}
