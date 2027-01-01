package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.notification.ChannelNotificationStatus
import com.todokanai.composepracticenew.notification.SystemNotificationStatus
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder
import com.todokanai.composepracticenew.repository.FileLauncher
import com.todokanai.composepracticenew.service.FileOperationProtection
import com.todokanai.composepracticenew.service.FileOperationServiceController
import com.todokanai.composepracticenew.service.FileOperationServiceControllerImpl
import com.todokanai.composepracticenew.tools.AndroidFileLauncher
import com.todokanai.composepracticenew.tools.LeftoverProgressInterruption
import com.todokanai.composepracticenew.tools.LeftoverProgressNotifications
import com.todokanai.composepracticenew.tools.LogUnexpectedFailureRecorder
import com.todokanai.composepracticenew.tools.MyNotification
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.tools.ResourceOperationMessages
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingModule {
    @Binds
    abstract fun bindFileOperationServiceController(impl: FileOperationServiceControllerImpl): FileOperationServiceController

    @Binds
    abstract fun bindOperationProtection(impl: FileOperationProtection): OperationProtection

    @Binds
    abstract fun bindNewFolderNameDefaults(impl: ResourceOperationMessages): NewFolderNameDefaults

    @Binds
    abstract fun bindFileOperationNotifier(impl: MyNotification): FileOperationNotifier

    @Binds
    abstract fun bindUnexpectedFailureRecorder(impl: LogUnexpectedFailureRecorder): UnexpectedFailureRecorder

    @Binds
    abstract fun bindLeftoverProgressNotifications(impl: LeftoverProgressInterruption): LeftoverProgressNotifications

    @Binds
    abstract fun bindSystemNotificationStatus(impl: ChannelNotificationStatus): SystemNotificationStatus

    @Binds
    abstract fun bindFileLauncher(impl: AndroidFileLauncher): FileLauncher
}
