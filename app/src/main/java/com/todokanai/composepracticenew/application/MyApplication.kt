package com.todokanai.composepracticenew.application

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.notification.NotificationChannels
import com.todokanai.composepracticenew.service.ConnectionServicePolicy
import com.todokanai.composepracticenew.service.FtpServiceController
import com.todokanai.composepracticenew.tools.LeftoverProgressNotifications
import com.todokanai.composepracticenew.ui.thumbnail.addThumbnailComponents
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MyApplication : Application(), ImageLoaderFactory {

    @Inject lateinit var connectionServicePolicy: ConnectionServicePolicy
    @Inject lateinit var connectionServiceController: FtpServiceController
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject @IoDispatcher lateinit var ioDispatcher: CoroutineDispatcher
    @Inject lateinit var notificationChannels: NotificationChannels
    @Inject lateinit var leftoverProgressNotifications: LeftoverProgressNotifications

    override fun onCreate() {
        super.onCreate()
        notificationChannels.createAll()
        leftoverProgressNotifications.interruptLeftoverProgress()
        observeRemoteConnection()
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { addThumbnailComponents(ioDispatcher) }
            .build()

    private fun observeRemoteConnection() {
        appScope.launch {
            connectionServicePolicy.startRequests
                .collect { serverName -> connectionServiceController.start(serverName) }
        }
    }
}
