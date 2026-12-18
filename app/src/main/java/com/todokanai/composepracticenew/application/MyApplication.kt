package com.todokanai.composepracticenew.application

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.myobjects.OperationConstants
import com.todokanai.composepracticenew.service.ConnectionServicePolicy
import com.todokanai.composepracticenew.service.FileOperationForegroundService
import com.todokanai.composepracticenew.service.FtpForegroundService
import com.todokanai.composepracticenew.service.FtpServiceController
import com.todokanai.composepracticenew.tools.LeftoverProgressNotifications
import com.todokanai.composepracticenew.ui.thumbnail.addThumbnailComponents
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MyApplication : Application(), ImageLoaderFactory {

    @Inject lateinit var connectionServicePolicy: ConnectionServicePolicy
    @Inject lateinit var connectionServiceController: FtpServiceController
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var leftoverProgressNotifications: LeftoverProgressNotifications

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        leftoverProgressNotifications.interruptLeftoverProgress()
        observeRemoteConnection()
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { addThumbnailComponents() }
            .build()

    private fun observeRemoteConnection() {
        appScope.launch {
            connectionServicePolicy.startRequests
                .collect { serverName -> connectionServiceController.start(serverName) }
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                FtpForegroundService.CHANNEL_ID,
                getString(R.string.ftp_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                FileOperationForegroundService.CHANNEL_ID,
                getString(R.string.file_operation_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                OperationConstants.CHANNEL_ID,
                getString(R.string.file_manager_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }
}
